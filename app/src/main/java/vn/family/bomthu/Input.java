package vn.family.bomthu;

import android.util.SparseArray;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Nhận phím từ remote và tay cầm. Mỗi tay cầm có deviceId riêng nên hai người chơi được trên cùng máy.
 * Sự kiện đến từ luồng giao diện, game đọc từ luồng vẽ, nên mọi hàm đều synchronized.
 */
final class Input implements Controls {
    private static final class Dev {
        final ArrayList<Integer> held = new ArrayList<>();
        int stick = NONE, hat = NONE;
    }

    private final SparseArray<Dev> devs = new SparseArray<>();
    private ArrayList<int[]> events = new ArrayList<>();

    private Dev dev(int id) {
        Dev d = devs.get(id);
        if (d == null) {
            d = new Dev();
            devs.put(id, d);
        }
        return d;
    }

    synchronized boolean onKey(KeyEvent e) {
        int code = e.getKeyCode();
        int dir = dirOf(code), btn = buttonOf(code);
        if (dir == NONE && btn < 0) return false;
        int id = e.getDeviceId();
        Dev d = dev(id);
        if (e.getAction() == KeyEvent.ACTION_DOWN) {
            if (dir != NONE) {
                d.held.remove(Integer.valueOf(dir));
                d.held.add(dir);
                if (e.getRepeatCount() == 0) events.add(new int[]{id, dir});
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
        int s = dirFrom(e.getAxisValue(MotionEvent.AXIS_X), e.getAxisValue(MotionEvent.AXIS_Y));
        int h = dirFrom(e.getAxisValue(MotionEvent.AXIS_HAT_X), e.getAxisValue(MotionEvent.AXIS_HAT_Y));
        if (s != d.stick) {
            d.stick = s;
            if (s != NONE) events.add(new int[]{id, s});
        }
        if (h != d.hat) {
            d.hat = h;
            if (h != NONE) events.add(new int[]{id, h});
        }
        return true;
    }

    /** Tay cầm bị rút hoặc tắt: thả hết phím đang giữ. */
    synchronized void reset() {
        for (int i = 0; i < devs.size(); i++) {
            Dev d = devs.valueAt(i);
            d.held.clear();
            d.stick = NONE;
            d.hat = NONE;
        }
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

    private static int dirFrom(float x, float y) {
        float ax = Math.abs(x), ay = Math.abs(y);
        if (Math.max(ax, ay) < 0.5f) return NONE;
        if (ax > ay) return x > 0 ? RIGHT : LEFT;
        return y > 0 ? DOWN : UP;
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
