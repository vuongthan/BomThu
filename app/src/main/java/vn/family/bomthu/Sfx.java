package vn.family.bomthu;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.SoundPool;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Random;

/**
 * Âm thanh được tổng hợp bằng code lúc khởi động, không cần file âm thanh.
 * Việc tổng hợp và ghi file chạy trên luồng nền để màn hình mở ngay.
 */
final class Sfx implements Sounds {
    private static final String TAG = "BomThu";
    private static final int RATE = 22050;
    private final SoundPool pool;
    // ids, ready, released chỉ đọc / ghi khi đang giữ khóa của đối tượng này
    private final int[] ids = new int[8];
    private boolean ready, released;
    private final long[] last = new long[8];
    private final Random pitch = new Random();
    /** Chỉ luồng nạp âm thanh dùng. */
    private final Random noise = new Random(7);

    Sfx(Context c) {
        pool = new SoundPool.Builder()
                .setMaxStreams(10)
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build())
                .build();
        final File dir = c.getCacheDir();
        Thread loader = new Thread("sfx-load") {
            @Override public void run() { loadAll(dir); }
        };
        loader.setDaemon(true);
        loader.start();
    }

    private void loadAll(File dir) {
        load(dir, PLACE, "place", sweep(0.09f, 260, 620, 0.5f));
        load(dir, BOOM, "boom", boom(0.65f));
        load(dir, PICK, "pick", notes(new float[]{988, 1319, 1760}, 0.06f, 0.35f));
        load(dir, TRAP, "trap", wobble(0.45f));
        load(dir, POP, "pop", pop(0.12f));
        load(dir, WIN, "win", notes(new float[]{523, 659, 784, 1047, 784, 1047}, 0.11f, 0.4f));
        load(dir, TICK, "tick", sweep(0.03f, 1200, 1200, 0.25f));
        load(dir, SAVE, "save", notes(new float[]{784, 988, 1175, 1568}, 0.07f, 0.35f));
        synchronized (this) {
            ready = !released;
        }
    }

    @Override public synchronized void play(int which) {
        if (!ready) return;
        int id = ids[which];
        if (id == 0) return;
        // Tránh nhiều tiếng nổ chồng lên nhau quá ồn
        long now = System.nanoTime();
        if (now - last[which] < 40_000_000L) return;
        last[which] = now;
        float v = which == BOOM ? 0.9f : 0.7f;
        pool.play(id, v, v, which == WIN ? 2 : 1, 0, which == BOOM ? 0.9f + pitch.nextFloat() * 0.2f : 1f);
    }

    synchronized void release() {
        if (released) return;
        released = true;
        ready = false;
        pool.release();
    }

    // ================= Tổng hợp âm =================

    private static short[] sweep(float dur, float f0, float f1, float vol) {
        int n = (int) (dur * RATE);
        short[] s = new short[n];
        double ph = 0;
        for (int i = 0; i < n; i++) {
            float t = i / (float) n;
            ph += 2 * Math.PI * (f0 + (f1 - f0) * t) / RATE;
            float env = (1 - t) * Math.min(1f, i / 80f);
            s[i] = (short) (Math.sin(ph) * env * vol * 32767);
        }
        return s;
    }

    private short[] boom(float dur) {
        int n = (int) (dur * RATE);
        short[] s = new short[n];
        float lp = 0;
        double ph = 0;
        for (int i = 0; i < n; i++) {
            float t = i / (float) n;
            float env = (float) Math.pow(1 - t, 2.2);
            float cut = 0.35f * (1 - t) + 0.03f;
            lp += cut * ((noise.nextFloat() * 2 - 1) - lp);
            ph += 2 * Math.PI * (90 - 50 * t) / RATE;
            float v = (lp * 2.2f + (float) Math.sin(ph) * 0.6f) * env;
            s[i] = (short) (Math.max(-1f, Math.min(1f, v)) * 0.85f * 32767);
        }
        return s;
    }

    private static short[] notes(float[] freqs, float each, float vol) {
        int per = (int) (each * RATE), n = per * freqs.length + RATE / 10;
        short[] s = new short[n];
        for (int k = 0; k < freqs.length; k++) {
            double ph = 0;
            for (int i = 0; i < per + RATE / 10 && k * per + i < n; i++) {
                ph += 2 * Math.PI * freqs[k] / RATE;
                float env = (float) Math.exp(-i / (RATE * 0.06f)) * Math.min(1f, i / 60f);
                float v = (float) (Math.sin(ph) + 0.3 * Math.sin(2 * ph)) * env * vol;
                int j = k * per + i;
                s[j] = (short) Math.max(-32767, Math.min(32767, s[j] + v * 32767));
            }
        }
        return s;
    }

    private static short[] wobble(float dur) {
        int n = (int) (dur * RATE);
        short[] s = new short[n];
        double ph = 0;
        for (int i = 0; i < n; i++) {
            float t = i / (float) n;
            float f = 520 - 300 * t + 60 * (float) Math.sin(t * 40);
            ph += 2 * Math.PI * f / RATE;
            s[i] = (short) (Math.sin(ph) * (1 - t) * 0.45f * 32767);
        }
        return s;
    }

    private short[] pop(float dur) {
        int n = (int) (dur * RATE);
        short[] s = new short[n];
        double ph = 0;
        for (int i = 0; i < n; i++) {
            float t = i / (float) n;
            ph += 2 * Math.PI * (900 + 900 * t) / RATE;
            float v = ((noise.nextFloat() * 2 - 1) * 0.5f + (float) Math.sin(ph) * 0.5f) * (float) Math.pow(1 - t, 3);
            s[i] = (short) (v * 0.7f * 32767);
        }
        return s;
    }

    private void load(File dir, int which, String name, short[] pcm) {
        try {
            File f = new File(dir, "sfx_" + name + ".wav");
            writeWav(f, pcm);
            synchronized (this) {
                if (!released) ids[which] = pool.load(f.getPath(), 1);
            }
        } catch (Exception e) {
            Log.w(TAG, "Không nạp được âm thanh " + name, e);
        }
    }

    private static void writeWav(File f, short[] pcm) throws IOException {
        try (FileOutputStream o = new FileOutputStream(f)) {
            int bytes = pcm.length * 2;
            byte[] h = new byte[44];
            put(h, 0, "RIFF");
            le32(h, 4, 36 + bytes);
            put(h, 8, "WAVEfmt ");
            le32(h, 16, 16);
            le16(h, 20, 1);
            le16(h, 22, 1);
            le32(h, 24, RATE);
            le32(h, 28, RATE * 2);
            le16(h, 32, 2);
            le16(h, 34, 16);
            put(h, 36, "data");
            le32(h, 40, bytes);
            o.write(h);
            byte[] b = new byte[bytes];
            for (int i = 0; i < pcm.length; i++) {
                b[2 * i] = (byte) pcm[i];
                b[2 * i + 1] = (byte) (pcm[i] >> 8);
            }
            o.write(b);
        }
    }

    private static void put(byte[] b, int at, String s) {
        for (int i = 0; i < s.length(); i++) b[at + i] = (byte) s.charAt(i);
    }

    private static void le32(byte[] b, int at, int v) {
        b[at] = (byte) v;
        b[at + 1] = (byte) (v >> 8);
        b[at + 2] = (byte) (v >> 16);
        b[at + 3] = (byte) (v >> 24);
    }

    private static void le16(byte[] b, int at, int v) {
        b[at] = (byte) v;
        b[at + 1] = (byte) (v >> 8);
    }
}
