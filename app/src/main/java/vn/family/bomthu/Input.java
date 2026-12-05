package vn.family.bomthu;

import android.content.Context;
import android.hardware.input.InputManager;
import android.os.Handler;
import android.os.Looper;
import android.util.SparseArray;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Nhận phím từ remote và tay cầm. Mỗi tay cầm có deviceId riêng nên hai người chơi được trên cùng máy.
 * Sự kiện đến từ luồng giao diện, game đọc từ luồng vẽ, nên mọi hàm đụng tới trạng thái đều synchronized.
 */
final class Input implements Controls, InputManager.InputDeviceListener {
    /** Cần analog: vượt STICK_ON mới nhận hướng, tụt dưới STICK_OFF mới thả. */
    private static final float STICK_ON = 0.55f, STICK_OFF = 0.42f;
    /** Trục chính phải lớn hơn trục phụ chừng này lần mới đổi hướng. */
    private static final float DOMINANCE = 1.15f;
    private static final int FROM_KEY = 0, FROM_HAT = 1, FROM_STICK = 2;
    /** Cùng một hướng từ hai nguồn trong khoảng này được coi là một lần bấm. */
    private static final long DUPLICATE_MS = 100;

    private static final class Dev {
        final ArrayList<Integer> held = new ArrayList<>();
        /** Hướng chính và hướng phụ (khi đẩy chéo) của cần và D-pad kiểu trục. */
        int stick = NONE, stickAlt = NONE, hat = NONE, hatAlt = NONE;
        int lastNavDir = NONE, lastNavFrom;
        long lastNavTime;

        void release() {
            held.clear();
            stick = stickAlt = hat = hatAlt = NONE;
            lastNavDir = NONE;
        }
    }

    private final SparseArray<Dev> devs = new SparseArray<>();
    private ArrayList<int[]> events = new ArrayList<>();
    private InputManager manager;

    private Dev dev(int id) {
        Dev d = devs.get(id);
        if (d == null) {
            d = new Dev();
            devs.put(id, d);
        }
        return d;
    }

    // ================= Cắm / rút tay cầm =================

    synchronized void attach(Context c) {
        if (manager != null) return;
        manager = (InputManager) c.getSystemService(Context.INPUT_SERVICE);
        if (manager != null) manager.registerInputDeviceListener(this, new Handler(Looper.getMainLooper()));
    }

    synchronized void detach() {
        if (manager == null) return;
        manager.unregisterInputDeviceListener(this);
        manager = null;
    }

    @Override public void onInputDeviceAdded(int deviceId) { }

    @Override public void onInputDeviceChanged(int deviceId) { }

    /** Tay cầm bị rút hoặc tắt: thả hết phím đang giữ của nó. */
    @Override public synchronized void onInputDeviceRemoved(int deviceId) {
        devs.remove(deviceId);
    }

    @Override public boolean hasDevice(int id) {
        // 0 và số âm là thiết bị ảo, không rút ra được
        return id <= 0 || InputDevice.getDevice(id) != null;
    }

    // ================= Sự kiện =================

    synchronized boolean onKey(KeyEvent e) {
        int code = e.getKeyCode();
        int dir = dirOf(code), btn = buttonOf(code);
        if (dir == NONE && btn < 0) return false;
        int id = e.getDeviceId();
        Dev d = dev(id);
        if (e.getAction() == KeyEvent.ACTION_DOWN) {
            if (dir != NONE) {
                // Phím lặp lại không được đổi thứ tự giữ, hướng bấm sau cùng vẫn đứng đầu
                if (e.getRepeatCount() == 0) {
                    d.held.remove(Integer.valueOf(dir));
                    d.held.add(dir);
                    navigate(d, id, dir, FROM_KEY, e.getEventTime());
                } else if (!d.held.contains(dir)) {
                    d.held.add(dir);
                }
            } else if (e.getRepeatCount() == 0) {
                events.add(new int[]{id, btn});
            }
        } else if (e.getAction() == KeyEvent.ACTION_UP && dir != NONE) {
            d.held.remove(Integer.valueOf(dir));
        }
        return true;
    }

    synchronized boolean onMotion(MotionEvent e) {
        int src = e.getSource();
        boolean pad = (src & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
                || (src & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD;
        if (!pad || e.getAction() != MotionEvent.ACTION_MOVE) return false;
        int id = e.getDeviceId();
        Dev d = dev(id);

        float x = e.getAxisValue(MotionEvent.AXIS_X), y = e.getAxisValue(MotionEvent.AXIS_Y);
        int s = stickDir(x, y, d.stick);
        d.stickAlt = stickAlt(x, y, s);
        if (s != d.stick) {
            d.stick = s;
            if (s != NONE) navigate(d, id, s, FROM_STICK, e.getEventTime());
        }

        updateHat(d, id, e.getAxisValue(MotionEvent.AXIS_HAT_X), e.getAxisValue(MotionEvent.AXIS_HAT_Y),
                e.getEventTime());
        return true;
    }

    /** D-pad kiểu trục: khi bấm chéo thì hướng mới bấm thêm là hướng chính, hướng cũ làm dự phòng. */
    private void updateHat(Dev d, int id, float x, float y, long time) {
        int h = x > 0.5f ? RIGHT : x < -0.5f ? LEFT : NONE;
        int v = y > 0.5f ? DOWN : y < -0.5f ? UP : NONE;
        int main, alt = NONE;
        if (h == NONE) main = v;
        else if (v == NONE) main = h;
        else if ((d.hat == h && d.hatAlt == v) || (d.hat == v && d.hatAlt == h)) return; // không đổi
        else if (d.hat == h) { main = v; alt = h; }
        else if (d.hat == v) { main = h; alt = v; }
        else { main = h; alt = v; }
        // Nhả một nửa của nút chéo không tính là bấm mới
        boolean pressed = main != NONE && main != d.hat && main != d.hatAlt;
        d.hat = main;
        d.hatAlt = alt;
        if (pressed) navigate(d, id, main, FROM_HAT, time);
    }

    /** Thêm sự kiện bấm hướng, bỏ qua bản trùng khi tay cầm gửi cả phím lẫn trục cho một lần bấm. */
    private void navigate(Dev d, int id, int dir, int from, long time) {
        if (d.lastNavDir == dir && d.lastNavFrom != from && Math.abs(time - d.lastNavTime) < DUPLICATE_MS) return;
        d.lastNavDir = dir;
        d.lastNavFrom = from;
        d.lastNavTime = time;
        events.add(new int[]{id, dir});
    }

    /** Thả hết phím đang giữ và bỏ các sự kiện chưa đọc (khi game bị tạm dừng hoặc mất tiêu điểm). */
    synchronized void reset() {
        for (int i = 0; i < devs.size(); i++) devs.valueAt(i).release();
        events.clear();
    }

    @Override public synchronized List<int[]> drain() {
        if (events.isEmpty()) return java.util.Collections.emptyList();
        List<int[]> out = events;
        events = new ArrayList<>();
        return out;
    }

    @Override public synchronized int heldDir(int id) {
        Dev d = devs.get(id);
        if (d == null) return NONE;
        if (!d.held.isEmpty()) return d.held.get(d.held.size() - 1);
        if (d.hat != NONE) return d.hat;
        return d.stick;
    }

    @Override public synchronized int heldDirFallback(int id, int primaryBlocked) {
        Dev d = devs.get(id);
        if (d == null) return NONE;
        for (int i = d.held.size() - 1; i >= 0; i--) {
            int dir = d.held.get(i);
            if (Controls.perpendicular(dir, primaryBlocked)) return dir;
        }
        if (Controls.perpendicular(d.hat, primaryBlocked)) return d.hat;
        if (Controls.perpendicular(d.hatAlt, primaryBlocked)) return d.hatAlt;
        if (Controls.perpendicular(d.stick, primaryBlocked)) return d.stick;
        if (Controls.perpendicular(d.stickAlt, primaryBlocked)) return d.stickAlt;
        return NONE;
    }

    /** Hướng của cần analog, có vùng trễ để không giật qua lại; prev là hướng đang nhận. */
    private static int stickDir(float x, float y, int prev) {
        float ax = Math.abs(x), ay = Math.abs(y);
        float max = Math.max(ax, ay);
        boolean keep = prev != NONE && along(x, y, prev) >= STICK_OFF;
        if (max < STICK_ON) return keep && max >= STICK_OFF ? prev : NONE;
        if (ax > ay * DOMINANCE) return x > 0 ? RIGHT : LEFT;
        if (ay > ax * DOMINANCE) return y > 0 ? DOWN : UP;
        // Gần đường chéo: giữ hướng cũ nếu vẫn còn đẩy về phía đó
        if (keep) return prev;
        if (ax > ay) return x > 0 ? RIGHT : LEFT;
        return y > 0 ? DOWN : UP;
    }

    /** Hướng thứ hai khi đẩy cần chéo, vuông góc với hướng chính. */
    private static int stickAlt(float x, float y, int main) {
        if (main == LEFT || main == RIGHT) return Math.abs(y) < STICK_ON ? NONE : y > 0 ? DOWN : UP;
        if (main == UP || main == DOWN) return Math.abs(x) < STICK_ON ? NONE : x > 0 ? RIGHT : LEFT;
        return NONE;
    }

    /** Độ đẩy của cần theo một hướng. */
    private static float along(float x, float y, int dir) {
        return x * DX[dir] + y * DY[dir];
    }

    private static int dirOf(int code) {
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_UP: return UP;
            case KeyEvent.KEYCODE_DPAD_DOWN: return DOWN;
            case KeyEvent.KEYCODE_DPAD_LEFT: return LEFT;
            case KeyEvent.KEYCODE_DPAD_RIGHT: return RIGHT;
            default: return NONE;
        }
    }

    private static int buttonOf(int code) {
        switch (code) {
            case KeyEvent.KEYCODE_BUTTON_A:
            case KeyEvent.KEYCODE_BUTTON_X:
            case KeyEvent.KEYCODE_BUTTON_Y:
            case KeyEvent.KEYCODE_BUTTON_L1:
            case KeyEvent.KEYCODE_BUTTON_R1:
            case KeyEvent.KEYCODE_BUTTON_C:
            case KeyEvent.KEYCODE_BUTTON_Z:
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
            case KeyEvent.KEYCODE_SPACE:
                return EV_ACTION;
            case KeyEvent.KEYCODE_BACK:
            case KeyEvent.KEYCODE_BUTTON_B:
            case KeyEvent.KEYCODE_ESCAPE:
                return EV_BACK;
            case KeyEvent.KEYCODE_BUTTON_START:
            case KeyEvent.KEYCODE_BUTTON_SELECT:
            case KeyEvent.KEYCODE_MENU:
                return EV_START;
            default:
                return -1;
        }
    }
}
