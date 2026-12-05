package vn.family.bomthu;

import android.app.Activity;
import android.graphics.Canvas;
import android.os.Build;
import android.util.Log;
import android.view.SurfaceHolder;
import android.view.SurfaceView;

import java.util.concurrent.atomic.AtomicBoolean;

/** Vòng lặp game chạy trên luồng riêng: cập nhật rồi vẽ, khoảng 60 khung hình mỗi giây. */
final class GameView extends SurfaceView implements SurfaceHolder.Callback {
    private static final String TAG = "BomThu";
    private static final long LOG_EVERY_NS = 1_000_000_000L;

    final Input input = new Input();
    private final Sfx sfx;
    private final Game game;
    private final Renderer renderer;

    // Chỉ dùng trên luồng giao diện
    private Worker worker;
    private boolean resumed, hasSurface;

    /** Luồng game nào giữ khóa này mới được chạy vòng lặp. */
    private final Object loopLock = new Object();
    /** Chỉ luồng game (đang giữ loopLock) đọc và ghi. */
    private boolean hwCanvas = Build.VERSION.SDK_INT >= 26;

    /** Một lần chạy của luồng game, có cờ dừng riêng nên luồng cũ không bao giờ bị "bật lại". */
    private final class Worker implements Runnable {
        final AtomicBoolean stopped = new AtomicBoolean();
        final Thread thread = new Thread(this, "game");

        @Override public void run() {
            // Nếu luồng cũ chưa kịp thoát thì chờ ở đây: không bao giờ có hai vòng lặp chạy song song
            synchronized (loopLock) {
                loop(stopped);
            }
        }
    }

    GameView(final Activity a) {
        super(a);
        sfx = new Sfx(a);
        String version = "";
        try {
            version = a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionName;
        } catch (Exception ignored) { }
        renderer = new Renderer(a.getResources(), version);
        game = new Game(input, sfx, new Runnable() {
            @Override public void run() {
                a.runOnUiThread(new Runnable() {
                    @Override public void run() { a.finish(); }
                });
            }
        });
        input.attach(a);
        getHolder().addCallback(this);
        setFocusable(true);
        setKeepScreenOn(true);
    }

    @Override public void surfaceCreated(SurfaceHolder h) {
        hasSurface = true;
        start();
    }

    @Override public void surfaceChanged(SurfaceHolder h, int format, int w, int hh) { }

    @Override public void surfaceDestroyed(SurfaceHolder h) {
        hasSurface = false;
        stop();
    }

    void onResume() {
        resumed = true;
        start();
    }

    void onPause() {
        resumed = false;
        stop();
        pauseGame();
    }

    /** Hộp thoại hay màn hình khác che mất game: tạm dừng nếu đang chơi. */
    void pauseForFocusLoss() {
        pauseGame();
    }

    private void pauseGame() {
        input.reset();
        synchronized (game) {
            game.onAppPaused();
        }
    }

    void release() {
        stop();
        // Giữ khóa game: nếu luồng cũ chưa thoát hẳn thì không giải phóng ảnh giữa lúc đang vẽ
        synchronized (game) {
            renderer.release();
        }
        input.detach();
        sfx.release();
    }

    private void start() {
        if (worker != null || !resumed || !hasSurface) return;
        worker = new Worker();
        worker.thread.start();
    }

    private void stop() {
        Worker w = worker;
        if (w == null) return;
        worker = null;
        w.stopped.set(true);
        try {
            w.thread.join(500);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        if (w.thread.isAlive()) Log.w(TAG, "Game thread chưa thoát sau 500 ms");
    }

    private void loop(AtomicBoolean stopped) {
        long last = System.nanoTime();
        long lastLog = last - LOG_EVERY_NS;
        SurfaceHolder holder = getHolder();
        while (!stopped.get()) {
            long now = System.nanoTime();
            float dt = Math.min(0.05f, (now - last) / 1e9f);
            last = now;
            Canvas c = null;
            try {
                synchronized (game) {
                    if (stopped.get()) break;
                    game.update(dt);
                }
                c = lock(holder);
                if (c != null) {
                    synchronized (game) {
                        renderer.draw(c, game);
                    }
                }
            } catch (Exception e) {
                // Ghi lại nhiều nhất một lần mỗi giây để không ngập log
                if (now - lastLog >= LOG_EVERY_NS) {
                    lastLog = now;
                    Log.e(TAG, "Lỗi trong vòng lặp game", e);
                }
            } finally {
                if (c != null) {
                    try {
                        holder.unlockCanvasAndPost(c);
                    } catch (Exception e) {
                        Log.w(TAG, "Không đẩy được khung hình", e);
                    }
                }
            }
            if (c == null) {
                try { Thread.sleep(16); } catch (InterruptedException ignored) { }
            }
        }
    }

    private Canvas lock(SurfaceHolder h) {
        if (!h.getSurface().isValid()) return null;
        if (hwCanvas) {
            try {
                return h.lockHardwareCanvas();
            } catch (Exception e) {
                // Một số máy lỗi với canvas phần cứng: chuyển sang canvas thường
                Log.w(TAG, "Không dùng được canvas phần cứng", e);
                hwCanvas = false;
            }
        }
        return h.lockCanvas();
    }
}
