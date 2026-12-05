package vn.family.bomthu;

import android.app.Activity;
import android.graphics.Canvas;
import android.os.Build;
import android.view.SurfaceHolder;
import android.view.SurfaceView;

/** Vòng lặp game chạy trên luồng riêng: cập nhật rồi vẽ, khoảng 60 khung hình mỗi giây. */
final class GameView extends SurfaceView implements SurfaceHolder.Callback, Runnable {
    final Input input = new Input();
    private final Sfx sfx;
    private final Game game;
    private final Renderer renderer;
    private Thread thread;
    private volatile boolean running;
    private volatile boolean hasSurface;
    private boolean hwCanvas = Build.VERSION.SDK_INT >= 26;

    GameView(final Activity a) {
        super(a);
        sfx = new Sfx(a);
        String version = "";
        try {
            version = a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionName;
        } catch (Exception ignored) { }
        renderer = new Renderer(version);
        game = new Game(input, sfx, new Runnable() {
            @Override public void run() {
                a.runOnUiThread(new Runnable() {
                    @Override public void run() { a.finish(); }
                });
            }
        });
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
        if (hasSurface) start();
    }

    void onPause() {
        stop();
        input.reset();
        synchronized (game) {
            game.onAppPaused();
        }
    }

    void release() { sfx.release(); }

    private synchronized void start() {
        if (running) return;
        running = true;
        thread = new Thread(this, "game");
        thread.start();
    }

    private void stop() {
        Thread t;
        synchronized (this) {
            running = false;
            t = thread;
            thread = null;
        }
        if (t != null) {
            try { t.join(500); } catch (InterruptedException ignored) { }
        }
    }

    @Override public void run() {
        long last = System.nanoTime();
        SurfaceHolder holder = getHolder();
        while (running) {
            long now = System.nanoTime();
            float dt = Math.min(0.05f, (now - last) / 1e9f);
            last = now;
            synchronized (game) {
                game.update(dt);
            }
            Canvas c = null;
            try {
                c = lock(holder);
                if (c != null) {
                    synchronized (game) {
                        renderer.draw(c, game);
                    }
                }
            } catch (Exception e) {
                // Một số máy lỗi với canvas phần cứng: chuyển sang canvas thường
                hwCanvas = false;
            } finally {
                if (c != null) {
                    try { holder.unlockCanvasAndPost(c); } catch (Exception ignored) { }
                }
            }
            if (c == null) {
                try { Thread.sleep(16); } catch (InterruptedException ignored) { }
            }
        }
    }

    private Canvas lock(SurfaceHolder h) {
        if (hwCanvas) {
            try {
                return h.lockHardwareCanvas();
            } catch (Exception e) {
                hwCanvas = false;
            }
        }
        return h.lockCanvas();
    }
}
