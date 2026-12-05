package vn.family.bomthu;

import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.util.Log;

import java.util.ArrayList;
import java.util.Random;

/**
 * Vẽ mọi thứ theo phong cách 2.5D dễ thương: sprite trong res/drawable-nodpi cộng với hình khối.
 * Những gì không đổi được vẽ sẵn vào ảnh nền; trong draw() không tạo đối tượng mới mỗi khung hình
 * (chuỗi chữ chỉ ghép lại khi giá trị hiển thị thay đổi).
 */
final class Renderer {
    private static final String TAG = "BomThu";

    // Màu theo người chơi / đội
    private static final int[] SLOT_COLOR = {0xFFFF5D73, 0xFF4D96FF};
    private static final int[] TEAM_COLOR = {0xFFFF5D73, 0xFF4D96FF, 0xFF2EC4B6, 0xFFFFA62B};
    /** Bom rơi từ trên trời, không thuộc đội nào. */
    private static final int NEUTRAL_COLOR = 0xFFB388FF;
    private static final int NAVY = 0xFF0B2A6B;
    private static final int LCD = 0xFF0C1E3E;
    private static final int CARD_BLUE = 0xFF2A6FDB;
    private static final int GOLD = 0xFFFFD166;
    private static final int WHITE = 0xFFFFFFFF;

    // Tia nước: 3 lớp từ ngoài vào trong
    private static final int[] SPLASH_COLOR = {0xFF1A75FF, 0xFF38C6FF, 0xFFD8F7FF};
    private static final float[] SPLASH_WIDTH = {0.82f, 0.56f, 0.24f};

    /** Màu vòng sáng dưới món đồ, đánh số theo Game.IT_*. */
    private static final int[] ITEM_COLOR = {
            0, 0xFF4D96FF, 0xFF00B4D8, 0xFFFF5D73, 0xFFFFD166, 0xFFFF9F1C, 0xFF2EC4B6};

    private static final int[] FESTIVE = {0xFFFF8FAB, 0xFFFFD166, 0xFF7BDFF2, 0xFFB9A3F5, 0xFF8AE06C};
    private static final int CONFETTI = 60;

    private static final String[] TIMES = {"×0", "×1", "×2", "×3", "×4", "×5", "×6", "×7", "×8", "×9"};
    private static final String[] SLOT_LABEL = {"1", "2"};
    private static final String[] HUMAN_NAME = {"Người 1", "Người 2"};

    // Hướng nhìn của sprite (nhìn phải = lật ảnh nhìn trái)
    private static final int VIEW_DOWN = 0, VIEW_UP = 1, VIEW_LEFT = 2;
    /** Khoảng trống dưới chân trong ảnh, tính theo chiều cao ảnh. */
    private static final float CHAR_PAD = 9f / 192f, BLOCK_PAD = 0.015f, BOMB_PAD = 7f / 160f;
    /** Vùng khuôn mặt trong ảnh nhìn xuống {trái, trên, cạnh}, theo ảnh 192 px, đánh số theo con vật. */
    private static final int[][] FACE = {{36, 2, 120}, {36, 0, 120}, {30, 2, 132}, {36, 6, 120}};
    /** Chiều cao nhân vật trên sân, tính theo ô. */
    private static final float CHAR_SIZE = 1.25f;
    private static final float HURRY_TIME = 0.7f, RAIN_FALL = 0.5f, GHOST_TIME = 1.2f;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bmp = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final Paint spot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Path star = new Path();
    private final RectF r = new RectF();

    private final PorterDuffColorFilter hurryFilter =
            new PorterDuffColorFilter(0xA0FF4D5A, PorterDuff.Mode.SRC_ATOP);
    private final PorterDuffColorFilter burnWhite =
            new PorterDuffColorFilter(0xC0FFFFFF, PorterDuff.Mode.SRC_ATOP);
    private final PorterDuffColorFilter burnAqua =
            new PorterDuffColorFilter(0xB038C6FF, PorterDuff.Mode.SRC_ATOP);
    private final PorterDuffColorFilter outFilter =
            new PorterDuffColorFilter(0xA0707C99, PorterDuff.Mode.SRC_ATOP);

    // Sprite, nạp một lần
    private final ArrayList<Bitmap> loaded = new ArrayList<>();
    private final Bitmap[][] sprAnimal = new Bitmap[4][3];
    private final Bitmap[] sprItem = new Bitmap[ITEM_COLOR.length];
    private final Bitmap[] sprBox = new Bitmap[3];
    private final Bitmap sprBomb, sprTent, sprPalm, sprCactus;
    private final Rect[] faceSrc = new Rect[4];

    // Ảnh nền vẽ sẵn, dựng lại khi đổi kích thước màn hình
    private Bitmap backdrop, lobby, floor;
    private int lastW, lastH;
    private float T, ox, oy, frame;
    private boolean released;

    /** Người chơi xếp từ xa tới gần, dùng lại mỗi khung hình. */
    private final Player[] sorted = new Player[8];

    private final float[] confX = new float[CONFETTI];
    private final float[] confY = new float[CONFETTI];
    private final float[] confSpeed = new float[CONFETTI];

    // Chuỗi ghép sẵn
    private final String versionLabel;
    private final String[] botName = new String[Player.ANIMAL_NAME.length];
    private final String[] trapStatus = new String[(int) Math.ceil(Game.TRAP_TIME) + 1];
    private final String[] levelLabel = new String[Game.LEVEL.length];
    private int lastSec = -1;
    private String clockText = "";

    private String endTitle;
    private int endWinner, endTeams;
    private final String[] endNames = new String[4];
    private final int[] endWins = new int[4];
    private final String[] endLines = new String[4];

    Renderer(Resources res, String version) {
        versionLabel = version == null || version.isEmpty() ? "" : "Bản " + version;
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        text.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        text.setTextAlign(Paint.Align.CENTER);
        textStroke.setTypeface(text.getTypeface());
        textStroke.setTextAlign(Paint.Align.CENTER);
        textStroke.setStyle(Paint.Style.STROKE);
        textStroke.setStrokeJoin(Paint.Join.ROUND);

        // Ngôi sao lấp lánh 4 cánh, bán kính 100 (luôn thu nhỏ khi vẽ nên không bị nhòe)
        star.moveTo(0, -100);
        star.quadTo(20, -20, 100, 0);
        star.quadTo(20, 20, 0, 100);
        star.quadTo(-20, 20, -100, 0);
        star.quadTo(-20, -20, 0, -100);
        star.close();

        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inScaled = false;
        loadAnimal(res, opts, Player.CAT, R.drawable.spr_cat_down, R.drawable.spr_cat_up, R.drawable.spr_cat_left);
        loadAnimal(res, opts, Player.BEAR, R.drawable.spr_bear_down, R.drawable.spr_bear_up, R.drawable.spr_bear_left);
        loadAnimal(res, opts, Player.RABBIT, R.drawable.spr_rabbit_down, R.drawable.spr_rabbit_up,
                R.drawable.spr_rabbit_left);
        loadAnimal(res, opts, Player.FROG, R.drawable.spr_frog_down, R.drawable.spr_frog_up, R.drawable.spr_frog_left);
        sprBomb = load(res, opts, R.drawable.spr_bomb_blue);
        sprItem[Game.IT_BOMB] = sprBomb;
        sprItem[Game.IT_FIRE] = load(res, opts, R.drawable.spr_item_fire);
        sprItem[Game.IT_SPEED] = load(res, opts, R.drawable.spr_item_speed);
        sprItem[Game.IT_SHIELD] = load(res, opts, R.drawable.spr_item_shield);
        sprItem[Game.IT_KICK] = load(res, opts, R.drawable.spr_item_kick);
        sprItem[Game.IT_MEGA] = load(res, opts, R.drawable.spr_item_mega);
        sprBox[0] = load(res, opts, R.drawable.spr_box_sand);
        sprBox[1] = load(res, opts, R.drawable.spr_box_gift);
        sprBox[2] = load(res, opts, R.drawable.spr_box_crate);
        sprTent = load(res, opts, R.drawable.spr_wall_tent);
        sprPalm = load(res, opts, R.drawable.spr_wall_palm);
        sprCactus = load(res, opts, R.drawable.spr_wall_cactus);

        Random rnd = new Random(42);
        for (int i = 0; i < CONFETTI; i++) {
            confX[i] = rnd.nextFloat();
            confY[i] = rnd.nextFloat();
            confSpeed[i] = 2f + rnd.nextFloat() * 3f;
        }
        for (int i = 0; i < botName.length; i++) botName[i] = Player.ANIMAL_NAME[i] + " (máy)";
        for (int i = 0; i < trapStatus.length; i++) trapStatus[i] = "Bị nhốt! " + i + "s";
        for (int i = 0; i < levelLabel.length; i++) {
            levelLabel[i] = Game.MENU[Game.MENU_LEVEL] + ":  < " + Game.LEVEL[i] + " >";
        }
    }

    private Bitmap load(Resources res, BitmapFactory.Options opts, int id) {
        Bitmap b = BitmapFactory.decodeResource(res, id, opts);
        if (b == null) {
            Log.w(TAG, "Không nạp được ảnh " + id);
            return null;
        }
        b.setHasMipMap(true); // thu nhỏ cho mượt
        loaded.add(b);
        return b;
    }

    private void loadAnimal(Resources res, BitmapFactory.Options opts, int animal, int down, int up, int left) {
        Bitmap d = load(res, opts, down);
        sprAnimal[animal][VIEW_DOWN] = d;
        sprAnimal[animal][VIEW_UP] = load(res, opts, up);
        sprAnimal[animal][VIEW_LEFT] = load(res, opts, left);
        if (d != null) {
            float k = d.getWidth() / 192f;
            int[] f = FACE[animal];
            faceSrc[animal] = new Rect(Math.round(f[0] * k), Math.round(f[1] * k),
                    Math.round((f[0] + f[2]) * k), Math.round((f[1] + f[2]) * k));
        }
    }

    /** Giải phóng ảnh. Gọi khi luồng game đã dừng; sau đó draw() không làm gì nữa. */
    void release() {
        released = true;
        for (int i = 0; i < loaded.size(); i++) loaded.get(i).recycle();
        loaded.clear();
        if (backdrop != null) backdrop.recycle();
        if (lobby != null) lobby.recycle();
        if (floor != null) floor.recycle();
        backdrop = lobby = floor = null;
    }

    // ================= Bố cục và ảnh nền =================

    private void layout(int w, int h) {
        if (w == lastW && h == lastH && floor != null) return;
        lastW = w;
        lastH = h;
        float margin = (float) Math.ceil(h * 0.016f); // chừa chỗ cho khung sân
        T = (float) Math.floor(Math.min((h - margin * 2) / Game.ROWS, w * 0.68f / Game.COLS));
        ox = (float) Math.floor((w - Game.COLS * T) / 2f);
        oy = (float) Math.floor((h - Game.ROWS * T) / 2f);
        frame = (float) Math.floor(Math.max(2f, Math.min(Math.min(ox, oy), T * 0.2f)));
        buildBackdrop(w, h);
        buildLobby(w, h);
        buildFloor();
        spot.setShader(new RadialGradient(w / 2f, h * 0.38f, h * 0.5f, 0xB0FFF3B0, 0x00FFF3B0,
                Shader.TileMode.CLAMP));
    }

    private static Bitmap newBitmap(Bitmap old, int w, int h) {
        if (old != null) old.recycle();
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        b.setDensity(Bitmap.DENSITY_NONE);
        return b;
    }

    private void gradientRect(Canvas c, int w, int h, int top, int middle, int bottom) {
        fill.setColor(WHITE);
        fill.setShader(new LinearGradient(0, 0, 0, h, new int[]{top, middle, bottom},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, fill);
        fill.setShader(null);
    }

    /** Nền xanh bóng quanh sân chơi, rắc thêm bong bóng và ngôi sao. */
    private void buildBackdrop(int w, int h) {
        backdrop = newBitmap(backdrop, w, h);
        Canvas c = new Canvas(backdrop);
        gradientRect(c, w, h, 0xFF3592FF, 0xFF1558C8, 0xFF0D3F9E);
        float u = h / 13f;
        Random rnd = new Random(7);
        for (int i = 0; i < 36; i++) {
            float x = rnd.nextFloat() * w, y = rnd.nextFloat() * h, br = u * (0.12f + rnd.nextFloat() * 0.4f);
            fill.setColor(0x12FFFFFF);
            c.drawCircle(x, y, br, fill);
            stroke.setColor(0x2EFFFFFF);
            stroke.setStrokeWidth(u * 0.03f);
            c.drawCircle(x, y, br, stroke);
            fill.setColor(0x55FFFFFF);
            c.drawCircle(x - br * 0.4f, y - br * 0.4f, br * 0.16f, fill);
        }
        for (int i = 0; i < 46; i++) {
            drawStar(c, rnd.nextFloat() * w, rnd.nextFloat() * h, u * (0.07f + rnd.nextFloat() * 0.14f),
                    (i & 1) == 0 ? 0x55FFFFFF : 0x66FFE27A);
        }
    }

    /** Khung sân, cát hai màu và viền cỏ. Tường, hộp, đồ vật được vẽ sau theo từng hàng. */
    private void buildFloor() {
        int bw = (int) (Game.COLS * T + frame * 2), bh = (int) (Game.ROWS * T + frame * 2);
        floor = newBitmap(floor, bw, bh);
        Canvas c = new Canvas(floor);

        // khung vát cạnh kiểu máy game
        bevel(c, bw, bh, 0f, NAVY);
        bevel(c, bw, bh, frame * 0.15f, 0xFFBFE6FF);
        bevel(c, bw, bh, frame * 0.38f, 0xFF4D96FF);
        bevel(c, bw, bh, frame * 0.68f, 0xFFFFD166);
        bevel(c, bw, bh, frame * 0.84f, NAVY);

        c.save();
        c.translate(frame, frame);
        Random rnd = new Random(3);
        for (int x = 0; x < Game.COLS; x++) {
            for (int y = 0; y < Game.ROWS; y++) {
                float l = x * T, t = y * T;
                boolean border = x == 0 || y == 0 || x == Game.COLS - 1 || y == Game.ROWS - 1;
                boolean even = ((x + y) & 1) == 0;
                if (border) {
                    fill.setColor(even ? 0xFF74D150 : 0xFF66C445);
                    c.drawRect(l, t, l + T, t + T, fill);
                    fill.setColor(0x40E8FF9A);
                    c.drawRect(l, t, l + T, t + T * 0.1f, fill);
                    for (int k = 0; k < 3; k++) {
                        drawTuft(c, l + T * (0.15f + rnd.nextFloat() * 0.7f), t + T * (0.25f + rnd.nextFloat() * 0.65f));
                    }
                    continue;
                }
                fill.setColor(even ? 0xFFF5D896 : 0xFFE9C67B);
                c.drawRect(l, t, l + T, t + T, fill);
                // vát nổi: sáng ở cạnh trên và trái, tối ở cạnh dưới
                fill.setColor(0x70FFF8DC);
                c.drawRect(l, t, l + T, t + T * 0.06f, fill);
                c.drawRect(l, t + T * 0.06f, l + T * 0.035f, t + T * 0.94f, fill);
                fill.setColor(0x28915F1E);
                c.drawRect(l, t + T * 0.94f, l + T, t + T, fill);
                if (rnd.nextFloat() < 0.28f) {
                    float px = l + T * (0.2f + rnd.nextFloat() * 0.6f), py = t + T * (0.25f + rnd.nextFloat() * 0.55f);
                    for (int k = 0; k < 2; k++) {
                        float qx = px + k * T * 0.13f, qy = py + k * T * 0.07f, q = T * (0.055f - k * 0.02f);
                        fill.setColor(0xFFCFA356);
                        c.drawOval(qx - q, qy - q * 0.7f, qx + q, qy + q * 0.7f, fill);
                        fill.setColor(0xB0FFF1C9);
                        c.drawCircle(qx - q * 0.3f, qy - q * 0.3f, q * 0.28f, fill);
                    }
                }
                if (rnd.nextFloat() < 0.07f) {
                    drawTuft(c, l + T * (0.2f + rnd.nextFloat() * 0.6f), t + T * (0.4f + rnd.nextFloat() * 0.45f));
                }
            }
        }
        // bóng đổ từ hàng cây và mép cỏ
        fill.setColor(0x30704A10);
        c.drawRect(T, T, (Game.COLS - 1) * T, T * 1.14f, fill);
        c.drawRect(T, T * 1.14f, T * 1.1f, (Game.ROWS - 1) * T, fill);
        stroke.setColor(0xFF46A632);
        stroke.setStrokeWidth(T * 0.07f);
        c.drawRect(T, T, (Game.COLS - 1) * T, (Game.ROWS - 1) * T, stroke);
        c.restore();
    }

    private void bevel(Canvas c, int w, int h, float inset, int color) {
        fill.setColor(color);
        float round = Math.max(1f, frame * 1.3f - inset);
        c.drawRoundRect(inset, inset, w - inset, h - inset, round, round, fill);
    }

    private void drawTuft(Canvas c, float x, float y) {
        stroke.setColor(0xFF3F9E2E);
        stroke.setStrokeWidth(T * 0.03f);
        c.drawLine(x, y, x - T * 0.06f, y - T * 0.08f, stroke);
        c.drawLine(x, y, x, y - T * 0.11f, stroke);
        c.drawLine(x, y, x + T * 0.06f, y - T * 0.08f, stroke);
    }

    /** Sảnh chờ lễ hội cho menu: trời, tia nắng, mây, cờ dây, đồi cỏ và bãi cát. */
    private void buildLobby(int w, int h) {
        lobby = newBitmap(lobby, w, h);
        Canvas c = new Canvas(lobby);
        gradientRect(c, w, h, 0xFF1B5FD3, 0xFF47ABFF, 0xFFC4F1FF);
        float u = h / 13f;

        fill.setColor(0x18FFFFFF);
        float sunX = w / 2f, sunY = u * 2.4f, far = w + h;
        for (int i = 0; i < 18; i++) {
            double a = i * Math.PI / 9, b = a + Math.PI / 18;
            path.reset();
            path.moveTo(sunX, sunY);
            path.lineTo(sunX + (float) Math.cos(a) * far, sunY + (float) Math.sin(a) * far);
            path.lineTo(sunX + (float) Math.cos(b) * far, sunY + (float) Math.sin(b) * far);
            path.close();
            c.drawPath(path, fill);
        }

        drawCloud(c, u * 2.6f, u * 3.1f, u * 0.75f);
        drawCloud(c, w - u * 3.2f, u * 2.4f, u * 0.9f);
        drawCloud(c, u * 4.6f, u * 6.2f, u * 0.5f);
        drawCloud(c, w - u * 4.4f, u * 5.9f, u * 0.6f);

        // dây cờ
        int flags = (int) (w / (u * 0.8f)) + 1;
        float px = 0, py = u * 0.1f;
        for (int i = 1; i <= flags; i++) {
            float nx = i * w / (float) flags;
            float ny = u * 0.1f + (float) Math.abs(Math.sin(nx / w * Math.PI * 3)) * u * 0.45f;
            path.reset();
            path.moveTo(px, py);
            path.lineTo(nx, ny);
            path.lineTo((px + nx) / 2f, (py + ny) / 2f + u * 0.6f);
            path.close();
            fill.setColor(FESTIVE[i % FESTIVE.length]);
            c.drawPath(path, fill);
            stroke.setColor(WHITE);
            stroke.setStrokeWidth(u * 0.05f);
            c.drawLine(px, py, nx, ny, stroke);
            px = nx;
            py = ny;
        }

        // đồi cỏ và bãi cát
        fill.setColor(0xFF58B93C);
        c.drawOval(-w * 0.25f, h - u * 2.8f, w * 0.65f, h + u * 3f, fill);
        fill.setColor(0xFF74D150);
        c.drawOval(w * 0.35f, h - u * 2.4f, w * 1.25f, h + u * 3f, fill);
        fill.setColor(0xFFF5D896);
        c.drawRect(0, h - u * 1.1f, w, h, fill);
        fill.setColor(0xFFFFF1C9);
        c.drawRect(0, h - u * 1.1f, w, h - u * 0.98f, fill);

        decor(c, sprPalm, u * 1.6f, h - u * 1.2f, u * 4f);
        decor(c, sprTent, u * 3.5f, h - u * 0.8f, u * 2.1f);
        decor(c, sprBox[1], u * 1.2f, h - u * 0.45f, u * 1.2f);
        decor(c, sprPalm, w - u * 1.6f, h - u * 1.2f, u * 4f);
        decor(c, sprCactus, w - u * 3.5f, h - u * 0.8f, u * 2f);
        decor(c, sprBox[2], w - u * 1.2f, h - u * 0.45f, u * 1.2f);
    }

    private void drawCloud(Canvas c, float x, float y, float s) {
        fill.setColor(0xFFEAF8FF);
        c.drawCircle(x - s, y, s * 0.62f, fill);
        c.drawCircle(x, y - s * 0.36f, s * 0.9f, fill);
        c.drawCircle(x + s * 1.05f, y, s * 0.66f, fill);
        c.drawRoundRect(x - s * 1.6f, y, x + s * 1.7f, y + s * 0.65f, s * 0.32f, s * 0.32f, fill);
    }

    private void decor(Canvas c, Bitmap b, float x, float bottom, float size) {
        softShadow(c, x, bottom - size * 0.04f, size * 0.4f);
        sprite(c, b, x, bottom, size, size);
    }

    // ================= Vẽ chính =================

    void draw(Canvas c, Game g) {
        if (released) return;
        int w = c.getWidth(), h = c.getHeight();
        layout(w, h);

        if (g.state == Game.S_MENU || g.state == Game.S_JOIN) {
            drawMenu(c, g, w, h);
            return;
        }

        c.drawBitmap(backdrop, 0, 0, bmp);
        c.save();
        if (g.shake > 0) {
            float k = g.shake * T * 0.25f;
            c.translate((float) Math.sin(g.time * 90) * k, (float) Math.cos(g.time * 77) * k);
        }
        c.drawBitmap(floor, ox - frame, oy - frame, bmp);
        drawSplashes(c, g);
        drawWorld(c, g);
        c.restore();

        drawHud(c, g, w, h);

        if (g.state == Game.S_PLAY && g.ready > 0) {
            String s = g.ready > 0.6f ? "Sẵn sàng…" : "Bắt đầu!";
            banner(c, s, w / 2f, h / 2f, T * 1.2f, WHITE, NAVY);
        } else if (g.state == Game.S_PLAY && g.roundLeft < Game.RAIN_TIME && g.roundLeft > Game.RAIN_TIME - 2.5f) {
            banner(c, "Mưa bom!", w / 2f, h / 2f, T * 1.2f, GOLD, 0xFFB5179E);
        }
        if (g.state == Game.S_PAUSE) drawPause(c, g, w, h);
        if (g.state == Game.S_END) drawEnd(c, g, w, h);
    }

    private float cx(float x) { return ox + (x + 0.5f) * T; }

    private float cy(float y) { return oy + (y + 0.5f) * T; }

    private static int rowOf(float y) { return (int) (y + 0.5f); }

    /** Vẽ từng hàng từ xa tới gần, để nhân vật đi phía sau được che bởi ngọn cây, nóc lều, nắp hộp. */
    private void drawWorld(Canvas c, Game g) {
        int n = sortPlayers(g);
        int next = 0;
        for (int y = 0; y < Game.ROWS; y++) {
            for (int x = 0; x < Game.COLS; x++) {
                int cell = g.cell[x][y];
                if (cell == Game.WALL) drawWall(c, x, y);
                else if (cell == Game.BOX) drawBox(c, g, x, y);
                else if (g.item[x][y] != Game.IT_NONE) drawItem(c, g, x, y);
            }
            for (int i = 0; i < g.bombs.size(); i++) {
                Game.Bomb b = g.bombs.get(i);
                if (rowOf(b.sy()) != y) continue;
                drawBombGround(c, g, b);
                if (b.fall <= 0) drawBombBody(c, b);
            }
            while (next < n && rowOf(sorted[next].py()) <= y) {
                Player p = sorted[next++];
                if (p.state != Player.DEAD) drawPlayer(c, g, p);
            }
        }
        // Những thứ ở trên cao: bom đang rơi, linh hồn, nhãn người chơi
        for (int i = 0; i < g.bombs.size(); i++) {
            Game.Bomb b = g.bombs.get(i);
            if (b.fall > 0) drawBombBody(c, b);
        }
        for (int i = 0; i < n; i++) {
            Player p = sorted[i];
            if (p.state == Player.DEAD) drawGhost(c, p);
            else if (!p.isBot()) drawBadge(c, p);
        }
    }

    private int sortPlayers(Game g) {
        int n = Math.min(g.players.size(), sorted.length);
        for (int i = 0; i < n; i++) {
            Player p = g.players.get(i);
            int j = i;
            while (j > 0 && sorted[j - 1].py() > p.py()) {
                sorted[j] = sorted[j - 1];
                j--;
            }
            sorted[j] = p;
        }
        return n;
    }

    // ================= Sân chơi =================

    /** Vẽ ảnh canh giữa theo x, đáy ở bottom. */
    private void sprite(Canvas c, Bitmap b, float x, float bottom, float w, float h) {
        r.set(x - w / 2f, bottom - h, x + w / 2f, bottom);
        if (b != null) {
            c.drawBitmap(b, null, r, bmp);
        } else {
            fill.setColor(0xFF8A9BB8); // thiếu ảnh: vẽ khối thay thế
            c.drawRoundRect(r, w * 0.2f, w * 0.2f, fill);
        }
    }

    private void softShadow(Canvas c, float x, float y, float rx) {
        fill.setColor(0x1E000000);
        c.drawOval(x - rx, y - rx * 0.36f, x + rx, y + rx * 0.36f, fill);
        fill.setColor(0x2A000000);
        c.drawOval(x - rx * 0.72f, y - rx * 0.25f, x + rx * 0.72f, y + rx * 0.25f, fill);
    }

    private void drawStar(Canvas c, float x, float y, float radius, int color) {
        fill.setColor(color);
        c.save();
        c.translate(x, y);
        c.scale(radius / 100f, radius / 100f);
        c.drawPath(star, fill);
        c.restore();
    }

    private void drawWall(Canvas c, int x, int y) {
        boolean border = x == 0 || y == 0 || x == Game.COLS - 1 || y == Game.ROWS - 1;
        // Viền ngoài xen kẽ dừa và xương rồng (bốn góc luôn là dừa); cột bên trong trộn thêm lều
        int kind = border ? (((x + y) & 1) == 0 ? 1 : 2) : (x * 7 + y * 13) % 3;
        Bitmap b = kind == 0 ? sprTent : kind == 1 ? sprPalm : sprCactus;
        float size = T * (kind == 1 ? 1.28f : 1.14f);
        if (y == Game.ROWS - 1) size = T * 1.06f; // hàng dưới cùng thấp hơn để không che người
        float bottom = oy + (y + 1) * T;
        softShadow(c, cx(x), bottom - T * 0.1f, T * 0.48f);
        sprite(c, b, cx(x), bottom + size * BLOCK_PAD, size, size);
    }

    private void drawBox(Canvas c, Game g, int x, int y) {
        float bx = cx(x), bottom = oy + (y + 1) * T;
        float w = T * 1.06f, h = T * 1.06f;
        float burn = g.burn[x][y];
        float k = 1f;
        if (burn > 0) {
            // bẹp dần và chớp trắng / xanh nước
            k = Math.min(1f, burn / Game.BURN_TIME);
            w *= 0.55f + 0.45f * k + 0.2f * (float) Math.sin((1f - k) * Math.PI);
            h *= 0.3f + 0.7f * k;
            bmp.setColorFilter(((int) (g.time * 18) & 1) == 0 ? burnWhite : burnAqua);
        }
        softShadow(c, bx, bottom - T * 0.07f, T * 0.52f);
        sprite(c, sprBox[g.boxColor[x][y] % sprBox.length], bx, bottom + h * BLOCK_PAD, w, h);
        bmp.setColorFilter(null);
        if (burn > 0) {
            for (int i = 0; i < 6; i++) {
                double a = i * Math.PI / 3 + x + y;
                float d = T * (0.25f + 0.4f * (1f - k));
                fill.setColor((i & 1) == 0 ? WHITE : 0xFF7BE3FF);
                c.drawCircle(bx + (float) Math.cos(a) * d, bottom - T * 0.45f + (float) Math.sin(a) * d,
                        T * 0.07f * k + 1f, fill);
            }
        }
    }

    private void drawItem(Canvas c, Game g, int x, int y) {
        int it = g.item[x][y];
        if (it <= Game.IT_NONE || it >= ITEM_COLOR.length) return;
        float ix = cx(x), iy = cy(y);
        float bob = (float) Math.sin(g.time * 4 + x + y) * T * 0.06f;
        float pulse = 0.5f + 0.5f * (float) Math.sin(g.time * 5 + x * 2 + y);
        int color = ITEM_COLOR[it];
        float py = iy + T * 0.29f;

        // bệ phát sáng
        fill.setColor(withAlpha(color, 70 + (int) (60 * pulse)));
        c.drawOval(ix - T * 0.47f, py - T * 0.2f, ix + T * 0.47f, py + T * 0.2f, fill);
        fill.setColor(color);
        c.drawOval(ix - T * 0.36f, py - T * 0.14f, ix + T * 0.36f, py + T * 0.14f, fill);
        fill.setColor(0xD0FFFFFF);
        c.drawOval(ix - T * 0.27f, py - T * 0.09f, ix + T * 0.27f, py + T * 0.09f, fill);
        softShadow(c, ix, py, T * 0.23f - bob * 0.4f);

        // quầng sáng sau món đồ
        float halo = iy - T * 0.08f + bob;
        fill.setColor(0x66FFFFFF);
        c.drawCircle(ix, halo, T * 0.35f, fill);
        stroke.setColor(color);
        stroke.setStrokeWidth(T * 0.05f);
        c.drawCircle(ix, halo, T * (0.37f + 0.03f * pulse), stroke);

        float size = T * (it == Game.IT_BOMB ? 0.74f : 0.82f);
        sprite(c, sprItem[it], ix, halo + size / 2f, size, size);
        drawStar(c, ix + T * 0.3f, halo - T * 0.27f, T * (0.05f + 0.09f * pulse), WHITE);
    }

    private static int ownerColor(Player p) {
        if (p.slot >= 0) return SLOT_COLOR[p.slot % SLOT_COLOR.length];
        if (p.team >= 0) return TEAM_COLOR[p.team % TEAM_COLOR.length];
        return NEUTRAL_COLOR;
    }

    /** Vòng sáng màu đội và bóng dưới đất của quả bom. */
    private void drawBombGround(Canvas c, Game g, Game.Bomb b) {
        float x = cx(b.sx()), y = cy(b.sy()) + T * 0.3f;
        float landed = b.fall > 0 ? 1f - Math.min(1f, b.fall / RAIN_FALL) : 1f;
        float pulse = 0.5f + 0.5f * (float) Math.sin(g.time * (b.t < HURRY_TIME ? 20 : 7));
        int color = ownerColor(b.owner);
        float rx = T * (0.44f + 0.05f * pulse);
        fill.setColor(withAlpha(color, 60 + (int) (70 * pulse)));
        c.drawOval(x - rx, y - rx * 0.42f, x + rx, y + rx * 0.42f, fill);
        stroke.setColor(color);
        stroke.setStrokeWidth(T * 0.05f);
        c.drawOval(x - rx, y - rx * 0.42f, x + rx, y + rx * 0.42f, stroke);
        float sh = T * 0.33f * (0.3f + 0.7f * landed); // bóng to dần khi bom rơi xuống
        fill.setColor(0x55000000);
        c.drawOval(x - sh, y - sh * 0.36f, x + sh, y + sh * 0.36f, fill);
    }

    private void drawBombBody(Canvas c, Game.Bomb b) {
        boolean hurry = b.t < HURRY_TIME;
        float age = Game.BOMB_TIME - b.t;
        float phase = age * 8f + (hurry ? (HURRY_TIME - b.t) * 20f : 0f);
        float jiggle = (float) Math.sin(phase) * (hurry ? 0.13f : 0.07f);
        float size = T * (hurry ? 1.02f : 0.96f);
        float bottom = oy + (b.sy() + 1) * T - T * 0.07f;
        if (b.fall > 0) {
            bottom -= b.fall * T * 6f;
            jiggle = -0.1f; // kéo dài khi đang rơi
        }
        float w = size * (1f + jiggle), h = size * (1f - jiggle);
        if (hurry && ((int) ((HURRY_TIME - b.t) * 14f) & 1) == 0) bmp.setColorFilter(hurryFilter);
        sprite(c, sprBomb, cx(b.sx()), bottom + h * BOMB_PAD, w, h);
        bmp.setColorFilter(null);
    }

    // ================= Tia nước =================

    private static int splashBits(Game g, int x, int y) {
        return g.inside(x, y) && g.flame[x][y] > 0 ? g.flameShape[x][y] : 0;
    }

    private static float splashPower(float left) {
        float p = 1f - left / Game.FLAME_TIME;
        return p < 0.15f ? 0.4f + 0.6f * p / 0.15f : 1f - (p - 0.15f) / 0.85f * 0.55f;
    }

    private void drawSplashes(Canvas c, Game g) {
        // Vẽ xong cả lớp ngoài rồi mới tới lớp trong, để các ô liền thành một dòng nước
        for (int layer = 0; layer < SPLASH_COLOR.length; layer++) {
            fill.setColor(SPLASH_COLOR[layer]);
            for (int x = 0; x < Game.COLS; x++) {
                for (int y = 0; y < Game.ROWS; y++) {
                    float f = g.flame[x][y];
                    if (f <= 0) continue;
                    float ripple = 1f + 0.07f * (float) Math.sin(g.time * 28 + x * 3 + y * 5 + layer);
                    drawSplashTile(c, g, x, y, T * SPLASH_WIDTH[layer] * splashPower(f) * ripple * 0.5f);
                }
            }
        }
        // bọt trắng
        for (int x = 0; x < Game.COLS; x++) {
            for (int y = 0; y < Game.ROWS; y++) {
                float f = g.flame[x][y];
                if (f <= 0) continue;
                float k = splashPower(f);
                float spread = 1f - f / Game.FLAME_TIME;
                float px = cx(x), py = cy(y);
                fill.setColor(WHITE);
                for (int s = 0; s < 5; s++) {
                    double a = (x * 7 + y * 13 + s * 2) * 1.7 + g.time * (4 + s);
                    float d = T * (0.17f + 0.25f * spread);
                    c.drawCircle(px + (float) Math.cos(a) * d, py + (float) Math.sin(a * 1.3) * d,
                            T * (0.025f + 0.016f * (s % 3)) * (0.5f + 0.5f * k), fill);
                }
                float twinkle = 0.5f + 0.5f * (float) Math.sin(g.time * 17 + x + y * 2);
                drawStar(c, px, py, T * (0.08f + 0.16f * twinkle) * k, WHITE);
            }
        }
    }

    private void drawSplashTile(Canvas c, Game g, int x, int y, float hw) {
        int shape = g.flameShape[x][y];
        float px = cx(x), py = cy(y), half = T * 0.5f;
        if ((shape & 1) != 0) {
            float l = px - half - (splashBits(g, x - 1, y) != 0 ? hw : 0f);
            float right = px + half + (splashBits(g, x + 1, y) != 0 ? hw : 0f);
            c.drawRoundRect(l, py - hw, right, py + hw, hw, hw, fill);
        }
        if ((shape & 2) != 0) {
            float t = py - half - (splashBits(g, x, y - 1) != 0 ? hw : 0f);
            float bottom = py + half + (splashBits(g, x, y + 1) != 0 ? hw : 0f);
            c.drawRoundRect(px - hw, t, px + hw, bottom, hw, hw, fill);
        }
        if ((shape & 4) != 0) {
            c.drawCircle(px, py, hw * 1.3f, fill);
            // nối tâm nổ với các nhánh
            if ((splashBits(g, x - 1, y) & 5) != 0) c.drawRect(px - half, py - hw, px, py + hw, fill);
            if ((splashBits(g, x + 1, y) & 5) != 0) c.drawRect(px, py - hw, px + half, py + hw, fill);
            if ((splashBits(g, x, y - 1) & 6) != 0) c.drawRect(px - hw, py - half, px + hw, py, fill);
            if ((splashBits(g, x, y + 1) & 6) != 0) c.drawRect(px - hw, py, px + hw, py + half, fill);
        }
    }

    // ================= Nhân vật =================

    private float feetOf(Player p) { return oy + (p.py() + 1) * T - T * 0.07f; }

    private float hopOf(Player p) {
        return p.state == Player.ALIVE && p.moving ? Math.abs((float) Math.sin(p.walk)) * T * 0.12f : 0f;
    }

    private static float floatOf(Player p, float unit) {
        return p.state == Player.TRAPPED ? unit * (0.08f + 0.04f * (float) Math.sin(p.walk * 1.5f)) : 0f;
    }

    /** Vẽ con vật: (x, feet) là chỗ chân chạm đất, size là cạnh ảnh. */
    private void drawAnimal(Canvas c, int animal, int facing, float x, float feet, float size, float tilt, int alpha) {
        int view = facing == Controls.UP ? VIEW_UP
                : facing == Controls.LEFT || facing == Controls.RIGHT ? VIEW_LEFT : VIEW_DOWN;
        c.save();
        if (tilt != 0f) c.rotate(tilt, x, feet);
        if (facing == Controls.RIGHT) c.scale(-1f, 1f, x, feet);
        bmp.setAlpha(alpha);
        sprite(c, sprAnimal[animal][view], x, feet + size * CHAR_PAD, size, size);
        bmp.setAlpha(255);
        c.restore();
    }

    private void drawPlayer(Canvas c, Game g, Player p) {
        boolean trapped = p.state == Player.TRAPPED;
        float x = cx(p.px()), feet = feetOf(p);
        float hop = hopOf(p), lift = floatOf(p, T);
        int alpha = p.invuln > 0 && ((int) (g.time * 12) & 1) == 0 ? 110 : 255;
        softShadow(c, x, feet - T * 0.02f, T * 0.34f * (1f - hop / T));

        float size = T * CHAR_SIZE, tilt = 0f;
        if (trapped) {
            float wobble = (float) Math.sin(p.walk * 2);
            x += wobble * T * 0.04f;
            size = T * 1.05f;
            tilt = wobble * 7f;
        } else if (p.moving) {
            tilt = (float) Math.sin(p.walk) * 4f;
        }
        drawAnimal(c, p.animal, p.facing, x, feet - hop - lift, size, tilt, alpha);

        float middle = feet - hop - lift - T * 0.52f;
        if (trapped) drawBubble(c, p, x, middle);
        if (p.shield) drawShield(c, g, x, middle - T * 0.04f);
        if (p.shieldPop > 0) drawShieldPop(c, p, x, middle);
    }

    /** Bong bóng nước đang nhốt người chơi, kèm vòng đếm ngược. */
    private void drawBubble(Canvas c, Player p, float x, float y) {
        float br = T * 0.62f, wobble = (float) Math.sin(p.walk * 2);
        float rx = br * (1f + 0.05f * wobble), ry = br * (1f - 0.05f * wobble);
        fill.setColor(0x6640C4FF);
        c.drawOval(x - rx, y - ry, x + rx, y + ry, fill);
        stroke.setColor(0xD0D8F7FF);
        stroke.setStrokeWidth(T * 0.04f);
        c.drawOval(x - rx, y - ry, x + rx, y + ry, stroke);
        stroke.setColor(0xF0FFFFFF);
        stroke.setStrokeWidth(T * 0.075f);
        c.drawArc(x - rx * 0.74f, y - ry * 0.74f, x + rx * 0.74f, y + ry * 0.74f, 195, 62, false, stroke);
        fill.setColor(0xE0FFFFFF);
        c.drawCircle(x + rx * 0.45f, y + ry * 0.42f, T * 0.05f, fill);

        float ring = br + T * 0.1f;
        stroke.setStrokeWidth(T * 0.075f);
        stroke.setColor(0x55FFFFFF);
        c.drawCircle(x, y, ring, stroke);
        stroke.setColor(0xFFFF5D73);
        float left = Math.max(0f, Math.min(1f, p.trap / Game.TRAP_TIME));
        c.drawArc(x - ring, y - ring, x + ring, y + ring, -90, 360 * left, false, stroke);
    }

    private void drawShield(Canvas c, Game g, float x, float y) {
        float sr = T * 0.66f * (1f + 0.035f * (float) Math.sin(g.time * 6));
        float shimmer = 0.5f + 0.5f * (float) Math.sin(g.time * 9);
        fill.setColor(0x2A40E0FF);
        c.drawCircle(x, y, sr, fill);
        stroke.setColor(withAlpha(0xFF5CF2FF, 130 + (int) (110 * shimmer)));
        stroke.setStrokeWidth(T * 0.05f);
        c.drawCircle(x, y, sr, stroke);
        stroke.setColor(GOLD);
        stroke.setStrokeWidth(T * 0.06f);
        float start = (g.time * 140f) % 360f;
        c.drawArc(x - sr, y - sr, x + sr, y + sr, start, 70, false, stroke);
        c.drawArc(x - sr, y - sr, x + sr, y + sr, start + 180, 70, false, stroke);
        for (int i = 0; i < 3; i++) {
            double a = g.time * 3 + i * Math.PI * 2 / 3;
            float sx = x + (float) Math.cos(a) * sr, sy = y + (float) Math.sin(a) * sr;
            drawStar(c, sx, sy, T * 0.14f, GOLD);
            fill.setColor(WHITE);
            c.drawCircle(sx, sy, T * 0.03f, fill);
        }
    }

    private void drawShieldPop(Canvas c, Player p, float x, float y) {
        float k = Math.max(0f, Math.min(1f, 1f - p.shieldPop / Game.SHIELD_POP_TIME));
        int alpha = (int) (255 * (1f - k));
        float pr = T * (0.6f + 0.8f * k);
        stroke.setColor(withAlpha(0xFF5CF2FF, alpha));
        stroke.setStrokeWidth(T * (0.03f + 0.12f * (1f - k)));
        c.drawCircle(x, y, pr, stroke);
        stroke.setColor(withAlpha(GOLD, alpha));
        stroke.setStrokeWidth(T * 0.04f);
        c.drawCircle(x, y, pr * 0.78f, stroke);
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4;
            drawStar(c, x + (float) Math.cos(a) * pr * 1.12f, y + (float) Math.sin(a) * pr * 1.12f,
                    T * 0.16f * (1f - k * 0.5f), withAlpha((i & 1) == 0 ? GOLD : WHITE, alpha));
        }
    }

    /** Linh hồn mờ bay lên rồi biến mất. */
    private void drawGhost(Canvas c, Player p) {
        if (p.goneT > GHOST_TIME) return;
        float a = Math.max(0f, 1f - p.goneT / GHOST_TIME);
        float x = cx(p.px()) + (float) Math.sin(p.goneT * 7) * T * 0.08f;
        float feet = feetOf(p) - p.goneT * T * 0.9f;
        drawAnimal(c, p.animal, Controls.DOWN, x, feet, T * CHAR_SIZE, 0f, (int) (a * 140));
        stroke.setColor(withAlpha(GOLD, (int) (a * 220)));
        stroke.setStrokeWidth(T * 0.06f);
        c.drawOval(x - T * 0.24f, feet - T * 1.36f, x + T * 0.24f, feet - T * 1.22f, stroke);
    }

    /** Nhãn số người chơi trên đầu. */
    private void drawBadge(Canvas c, Player p) {
        float x = cx(p.px());
        float above = p.state == Player.TRAPPED ? 1.62f : 1.46f;
        float y = feetOf(p) - hopOf(p) - floatOf(p, T) - T * above;
        int color = SLOT_COLOR[p.slot % SLOT_COLOR.length];
        fill.setColor(WHITE);
        c.drawRoundRect(x - T * 0.22f, y - T * 0.19f, x + T * 0.22f, y + T * 0.19f, T * 0.13f, T * 0.13f, fill);
        path.reset();
        path.moveTo(x - T * 0.11f, y + T * 0.17f);
        path.lineTo(x + T * 0.11f, y + T * 0.17f);
        path.lineTo(x, y + T * 0.3f);
        path.close();
        c.drawPath(path, fill);
        fill.setColor(color);
        c.drawRoundRect(x - T * 0.18f, y - T * 0.15f, x + T * 0.18f, y + T * 0.15f, T * 0.1f, T * 0.1f, fill);
        text.setColor(WHITE);
        text.setTextSize(T * 0.27f);
        c.drawText(SLOT_LABEL[p.slot % SLOT_LABEL.length], x, y + T * 0.095f, text);
    }

    // ================= Bảng thông tin hai bên =================

    private void drawHud(Canvas c, Game g, int w, int h) {
        float panelW = ox - frame;
        if (panelW < T * 2.2f) return;
        float pad = T * 0.22f;
        float rightX = ox + Game.COLS * T + frame + pad;
        float cardW = panelW - pad * 2;
        float clockH = T * 2.05f;

        drawClock(c, g, rightX, pad, cardW, clockH);

        float ly = pad, ry = pad + clockH + pad;
        for (int i = 0; i < g.players.size(); i++) {
            Player p = g.players.get(i);
            boolean left = p.slot == 0 || (p.slot == 1 && g.mode == Game.M_COOP);
            float x = left ? pad : rightX;
            float y = left ? ly : ry;
            float ch = T * 2.6f;
            if (y + ch > h) continue;
            drawCard(c, g, p, x, y, cardW, ch);
            if (left) ly += ch + pad; else ry += ch + pad;
        }
    }

    private void drawClock(Canvas c, Game g, float x, float y, float w, float h) {
        int sec = Math.max(0, (int) Math.ceil(g.roundLeft));
        if (sec != lastSec) {
            lastSec = sec;
            int m = sec / 60, s = sec % 60;
            clockText = (m < 10 ? "0" : "") + m + (s < 10 ? ":0" : ":") + s;
        }
        boolean rain = g.roundLeft < Game.RAIN_TIME;
        boolean blink = ((int) (g.time * 4) & 1) == 0;
        glossyCard(c, x, y, w, h, CARD_BLUE, rain && blink ? 0xFFFF5D73 : 0xFF9FD4FF, T);
        float in = T * 0.17f;
        fill.setColor(LCD);
        c.drawRoundRect(x + in, y + in, x + w - in, y + h - in, T * 0.18f, T * 0.18f, fill);
        stroke.setColor(0xFF5A8FD8);
        stroke.setStrokeWidth(T * 0.03f);
        c.drawRoundRect(x + in, y + in, x + w - in, y + h - in, T * 0.18f, T * 0.18f, stroke);

        float mid = x + w / 2f, max = w - in * 3;
        text.setColor(rain ? (blink ? GOLD : 0xFFFF5D73) : 0xFF9FD4FF);
        drawFit(c, rain ? "MƯA BOM!" : "GIỚI HẠN", mid, y + T * 0.68f, T * 0.36f, max);
        text.setColor(rain ? 0xFFFF8A96 : 0xFF7BFFEA);
        drawFit(c, clockText, mid, y + T * 1.58f, T * 0.9f, max);
    }

    private void drawCard(Canvas c, Game g, Player p, float x, float y, float w, float h) {
        boolean dead = p.state == Player.DEAD;
        int color = ownerColor(p);
        glossyCard(c, x, y, w, h, dead ? 0xFF4A5775 : CARD_BLUE, dead ? 0xFF8C97B0 : color, T);

        // thanh tên
        fill.setColor(dead ? 0xFF6B7690 : color);
        c.drawRoundRect(x + T * 0.13f, y + T * 0.13f, x + w - T * 0.13f, y + T * 0.65f, T * 0.16f, T * 0.16f, fill);
        fill.setColor(0x45FFFFFF);
        c.drawRoundRect(x + T * 0.2f, y + T * 0.17f, x + w - T * 0.2f, y + T * 0.36f, T * 0.1f, T * 0.1f, fill);
        String name = p.isBot() ? botName[p.animal] : HUMAN_NAME[p.slot % HUMAN_NAME.length];
        outlinedFit(c, name, x + w / 2f, y + T * 0.51f, T * 0.34f, w - T * 0.4f, WHITE, 0x990B2A6B);

        // chân dung
        float fx = x + T * 0.68f, fy = y + T * 1.27f;
        fill.setColor(dead ? 0xFFC3C9D8 : 0xFFEAF6FF);
        c.drawCircle(fx, fy, T * 0.5f, fill);
        stroke.setColor(WHITE);
        stroke.setStrokeWidth(T * 0.05f);
        c.drawCircle(fx, fy, T * 0.5f, stroke);
        Bitmap face = sprAnimal[p.animal][VIEW_DOWN];
        if (face != null) {
            if (dead) bmp.setColorFilter(outFilter);
            r.set(fx - T * 0.46f, fy - T * 0.46f, fx + T * 0.46f, fy + T * 0.46f);
            c.drawBitmap(face, faceSrc[p.animal], r, bmp);
            bmp.setColorFilter(null);
        }

        // tình trạng
        String status;
        int statusColor = WHITE;
        if (dead) {
            status = "Thua rồi";
            statusColor = 0xFFD0D7E6;
        } else if (p.state == Player.TRAPPED) {
            int s = Math.max(0, Math.min(trapStatus.length - 1, (int) Math.ceil(p.trap)));
            status = trapStatus[s];
            statusColor = ((int) (g.time * 5) & 1) == 0 ? GOLD : 0xFFFFB3BD;
        } else {
            status = g.mode == Game.M_COOP ? g.teamName[p.team] : Player.ANIMAL_NAME[p.animal];
        }
        float textX = x + T * 1.28f;
        text.setTextAlign(Paint.Align.LEFT);
        text.setColor(statusColor);
        drawFit(c, status, textX, y + T * 1.1f, T * 0.3f, w - T * 1.42f);
        text.setTextAlign(Paint.Align.CENTER);

        // huy hiệu khiên và giày đá bom
        float badge = Math.min(T * 0.56f, (w - T * 1.42f) / 2.1f);
        float bx = textX + badge / 2f;
        if (p.shield && !dead) {
            drawPower(c, Game.IT_SHIELD, bx, y + T * 1.52f, badge);
            bx += badge * 1.1f;
        }
        if (p.canKick && !dead) drawPower(c, Game.IT_KICK, bx, y + T * 1.52f, badge);

        // chỉ số: bom, tầm nổ, tốc độ
        float top = y + h - T * 0.76f, in = T * 0.13f;
        fill.setColor(LCD);
        c.drawRoundRect(x + in, top, x + w - in, y + h - in, T * 0.17f, T * 0.17f, fill);
        float step = (w - in * 2) / 3f;
        float icon = Math.min(T * 0.56f, step * 0.55f);
        float size = Math.min(T * 0.36f, step * 0.38f);
        float iy = (top + y + h - in) / 2f;
        int speed = 1 + Math.round((p.speed - Player.BASE_SPEED) / Player.SPEED_STEP);
        text.setTextAlign(Paint.Align.LEFT);
        text.setColor(WHITE);
        text.setTextSize(size);
        for (int i = 0; i < 3; i++) {
            int it = i == 0 ? Game.IT_BOMB : i == 1 ? Game.IT_FIRE : Game.IT_SPEED;
            int value = i == 0 ? p.maxBombs : i == 1 ? p.range : speed;
            float mid = x + in + step * (i + 0.5f);
            sprite(c, sprItem[it], mid - icon * 0.42f, iy + icon / 2f, icon, icon);
            c.drawText(TIMES[Math.max(0, Math.min(TIMES.length - 1, value))], mid + icon * 0.1f, iy + size * 0.36f,
                    text);
        }
        text.setTextAlign(Paint.Align.CENTER);
    }

    private void drawPower(Canvas c, int it, float x, float y, float size) {
        fill.setColor(0xE6FFFFFF);
        c.drawCircle(x, y, size * 0.5f, fill);
        stroke.setColor(ITEM_COLOR[it]);
        stroke.setStrokeWidth(size * 0.09f);
        c.drawCircle(x, y, size * 0.5f, stroke);
        sprite(c, sprItem[it], x, y + size * 0.41f, size * 0.82f, size * 0.82f);
    }

    private void glossyCard(Canvas c, float x, float y, float w, float h, int base, int border, float u) {
        float round = u * 0.28f;
        fill.setColor(0x55000000);
        c.drawRoundRect(x, y + u * 0.1f, x + w, y + h + u * 0.1f, round, round, fill);
        fill.setColor(base);
        c.drawRoundRect(x, y, x + w, y + h, round, round, fill);
        fill.setColor(0x28FFFFFF);
        c.drawRoundRect(x + u * 0.08f, y + u * 0.08f, x + w - u * 0.08f, y + h * 0.46f, round, round, fill);
        stroke.setColor(border);
        stroke.setStrokeWidth(u * 0.09f);
        c.drawRoundRect(x, y, x + w, y + h, round, round, stroke);
        stroke.setColor(0x90FFFFFF);
        stroke.setStrokeWidth(u * 0.025f);
        c.drawRoundRect(x + u * 0.08f, y + u * 0.08f, x + w - u * 0.08f, y + h - u * 0.08f,
                round * 0.8f, round * 0.8f, stroke);
    }

    // ================= Menu và các lớp phủ =================

    private void drawMenu(Canvas c, Game g, int w, int h) {
        c.drawBitmap(lobby, 0, 0, bmp);
        float u = h / 13f, mid = w / 2f;

        // bong bóng bay lên
        for (int i = 0; i < 9; i++) {
            float bx = w * ((i * 0.137f + 0.04f) % 1f) + (float) Math.sin(g.time + i) * u * 0.2f;
            float by = h + u - (g.time * u * (0.35f + 0.06f * i) + i * h * 0.173f) % (h + u * 2);
            float br = u * (0.13f + 0.05f * (i % 4));
            fill.setColor(0x28FFFFFF);
            c.drawCircle(bx, by, br, fill);
            stroke.setColor(0x90FFFFFF);
            stroke.setStrokeWidth(u * 0.03f);
            c.drawCircle(bx, by, br, stroke);
            fill.setColor(0xC0FFFFFF);
            c.drawCircle(bx - br * 0.35f, by - br * 0.35f, br * 0.2f, fill);
        }

        drawTitle(c, g, mid, u * 2.48f + (float) Math.sin(g.time * 2) * u * 0.05f, u * 1.75f);

        fill.setColor(0xC00B2A6B);
        c.drawRoundRect(mid - u * 5.2f, u * 2.88f, mid + u * 5.2f, u * 3.48f, u * 0.3f, u * 0.3f, fill);
        text.setColor(WHITE);
        drawFit(c, "Đặt bom • Phá hộp quà • Nhặt đồ • Cứu bạn", mid, u * 3.31f, u * 0.38f, u * 10f);

        // bốn con vật nhảy múa
        float ground = u * 5.6f;
        for (int i = 0; i < 4; i++) {
            float ax = mid + (i - 1.5f) * u * 1.85f;
            float jump = Math.abs((float) Math.sin(g.time * 3 + i * 0.8f));
            softShadow(c, ax, ground, u * (0.55f - 0.18f * jump));
            drawAnimal(c, i, Controls.DOWN, ax, ground - jump * u * 0.35f, u * 1.75f,
                    (float) Math.sin(g.time * 3 + i * 0.8f) * 4f, 255);
        }

        if (g.state == Game.S_JOIN) {
            drawJoin(c, g, mid, u);
            drawVersion(c, w, u);
            return;
        }

        float top = u * 5.95f, itemH = u * 0.95f;
        for (int i = 0; i < Game.MENU.length; i++) {
            boolean sel = i == g.menuSel;
            String label = i == Game.MENU_LEVEL ? levelLabel[g.difficulty] : Game.MENU[i];
            drawPill(c, g, label, mid, top + i * (itemH + u * 0.18f), u * (sel ? 9.4f : 9f), itemH, sel, u);
        }
        fill.setColor(0xD00B2A6B);
        c.drawRoundRect(mid - u * 7.6f, h - u * 0.82f, mid + u * 7.6f, h - u * 0.18f, u * 0.32f, u * 0.32f, fill);
        text.setColor(WHITE);
        drawFit(c, "Cần / D-pad: di chuyển   •   A: đặt bom   •   START: tạm dừng   •   B: quay lại",
                mid, h - u * 0.4f, u * 0.3f, u * 14.8f);
        drawVersion(c, w, u);
    }

    private void drawTitle(Canvas c, Game g, float x, float y, float size) {
        textStroke.setTextSize(size);
        textStroke.setColor(NAVY);
        textStroke.setStrokeWidth(size * 0.28f);
        c.drawText("BOM THÚ", x, y + size * 0.08f, textStroke); // bóng chữ
        c.drawText("BOM THÚ", x, y, textStroke);
        textStroke.setColor(WHITE);
        textStroke.setStrokeWidth(size * 0.15f);
        c.drawText("BOM THÚ", x, y, textStroke);
        text.setTextSize(size);
        text.setColor(0xFFFFC21F);
        c.drawText("BOM THÚ", x, y, text);
        float half = text.measureText("BOM THÚ") / 2f;
        float twinkle = 0.5f + 0.5f * (float) Math.sin(g.time * 4);
        drawStar(c, x - half - size * 0.35f, y - size * 0.6f, size * (0.16f + 0.12f * twinkle), WHITE);
        drawStar(c, x + half + size * 0.35f, y - size * 0.2f, size * (0.28f - 0.12f * twinkle), GOLD);
    }

    private void drawJoin(Canvas c, Game g, float mid, float u) {
        glossyCard(c, mid - u * 5f, u * 6.1f, u * 10f, u * 4.8f, CARD_BLUE, SLOT_COLOR[1], u);
        outlinedFit(c, "Người chơi 2", mid, u * 7.15f, u * 0.65f, u * 9f, WHITE, NAVY);
        float pulse = 0.5f + 0.5f * (float) Math.sin(g.time * 5);
        drawPill(c, g, "Bấm nút A trên tay cầm thứ hai", mid, u * 7.65f, u * (8.4f + 0.2f * pulse), u * 0.95f,
                true, u);
        outlinedFit(c, "Người 1 (Mèo) đã sẵn sàng", mid, u * 9.5f, u * 0.38f, u * 9f, 0xFFB9FF9E, NAVY);
        text.setColor(0xFFD6E8FF);
        drawFit(c, "B: quay lại", mid, u * 10.4f, u * 0.34f, u * 9f);
    }

    /** Nút bầu dục bóng; nút đang chọn có màu vàng và quầng sáng. */
    private void drawPill(Canvas c, Game g, String label, float x, float top, float w, float h, boolean sel, float u) {
        float l = x - w / 2f, right = x + w / 2f, bottom = top + h;
        if (sel) {
            float pulse = 0.5f + 0.5f * (float) Math.sin(g.time * 6);
            for (int i = 3; i >= 1; i--) {
                float grow = i * u * (0.05f + 0.025f * pulse);
                fill.setColor(0x38FFE27A);
                c.drawRoundRect(l - grow, top - grow, right + grow, bottom + grow, h / 2f + grow, h / 2f + grow, fill);
            }
        }
        fill.setColor(0x50000000);
        c.drawRoundRect(l, top + u * 0.09f, right, bottom + u * 0.09f, h / 2f, h / 2f, fill);
        fill.setColor(sel ? 0xFFE08A00 : 0xFF174A9E);
        c.drawRoundRect(l, top, right, bottom, h / 2f, h / 2f, fill);
        fill.setColor(sel ? 0xFFFFBE1F : CARD_BLUE);
        c.drawRoundRect(l, top, right, bottom - h * 0.12f, h * 0.44f, h * 0.44f, fill);
        fill.setColor(0x48FFFFFF);
        c.drawRoundRect(l + h * 0.3f, top + h * 0.08f, right - h * 0.3f, top + h * 0.4f, h * 0.16f, h * 0.16f, fill);
        stroke.setColor(sel ? WHITE : 0xC0BFE0FF);
        stroke.setStrokeWidth(u * (sel ? 0.08f : 0.04f));
        c.drawRoundRect(l, top, right, bottom, h / 2f, h / 2f, stroke);
        outlinedFit(c, label, x, top + h * 0.64f, u * 0.43f, w - h * 1.4f, WHITE, sel ? 0xFF8A4B00 : NAVY);
        if (sel) {
            drawStar(c, l + h * 0.52f, top + h * 0.48f, h * 0.24f, WHITE);
            drawStar(c, right - h * 0.52f, top + h * 0.48f, h * 0.24f, WHITE);
        }
    }

    private void drawVersion(Canvas c, int w, float u) {
        if (versionLabel.isEmpty()) return;
        text.setTextSize(u * 0.28f);
        float tw = text.measureText(versionLabel);
        float right = w - u * 0.25f;
        fill.setColor(0xC00B2A6B);
        c.drawRoundRect(right - tw - u * 0.36f, u * 0.2f, right, u * 0.7f, u * 0.25f, u * 0.25f, fill);
        text.setTextAlign(Paint.Align.RIGHT);
        text.setColor(WHITE);
        c.drawText(versionLabel, right - u * 0.18f, u * 0.55f, text);
        text.setTextAlign(Paint.Align.CENTER);
    }

    private void drawPause(Canvas c, Game g, int w, int h) {
        fill.setColor(0xA0051636);
        c.drawRect(0, 0, w, h, fill);
        float u = h / 13f, mid = w / 2f;
        glossyCard(c, mid - u * 4.6f, u * 3.3f, u * 9.2f, u * 6.1f, 0xFF1F5CC0, 0xFF9FD4FF, u);
        outlinedFit(c, "Tạm dừng", mid, u * 4.55f, u * 0.8f, u * 8f, GOLD, NAVY);
        for (int i = 0; i < Game.PAUSE.length; i++) {
            boolean sel = i == g.pauseSel;
            drawPill(c, g, Game.PAUSE[i], mid, u * 5.35f + i * u * 1.25f, u * (sel ? 7.5f : 7.1f), u * 0.95f, sel, u);
        }
        drawVersion(c, w, u);
    }

    /** Chỉ ghép lại chữ màn kết thúc khi kết quả thay đổi. */
    private void cacheEndText(Game g) {
        boolean stale = endTitle == null || g.winner != endWinner || g.teamCount != endTeams;
        // so sánh tham chiếu là đủ: tên đội chỉ đổi khi ván mới gán chuỗi khác
        for (int t = 0; !stale && t < g.teamCount; t++) {
            stale = endNames[t] != g.teamName[t] || endWins[t] != g.wins[t];
        }
        if (!stale) return;
        endWinner = g.winner;
        endTeams = g.teamCount;
        for (int t = 0; t < g.teamCount; t++) {
            endNames[t] = g.teamName[t];
            endWins[t] = g.wins[t];
            endLines[t] = g.teamName[t] + ":  " + g.wins[t] + " ván thắng";
        }
        endTitle = g.winner < 0 ? "Hòa rồi!" : g.teamName[g.winner] + " thắng!";
    }

    private void drawEnd(Canvas c, Game g, int w, int h) {
        cacheEndText(g);
        float u = h / 13f, mid = w / 2f, stage = u * 6.25f;
        fill.setColor(0xB0071A45);
        c.drawRect(0, 0, w, h, fill);
        c.drawRect(0, 0, w, h, spot);

        // hai luồng đèn sân khấu đảo qua lại
        float sway = (float) Math.sin(g.endT * 1.6f) * u * 1.5f;
        fill.setColor(0x24FFF3B0);
        for (int side = -1; side <= 1; side += 2) {
            path.reset();
            path.moveTo(mid + side * (u * 5f + sway), -u);
            path.lineTo(mid - u * 2.2f, stage);
            path.lineTo(mid + u * 2.2f, stage);
            path.close();
            c.drawPath(path, fill);
        }
        fill.setColor(0xFFE0A21F);
        c.drawOval(mid - u * 3.4f, stage - u * 0.38f, mid + u * 3.4f, stage + u * 0.52f, fill);
        fill.setColor(GOLD);
        c.drawOval(mid - u * 3.4f, stage - u * 0.48f, mid + u * 3.4f, stage + u * 0.36f, fill);
        fill.setColor(0xFFFFF0B8);
        c.drawOval(mid - u * 2.6f, stage - u * 0.34f, mid + u * 2.6f, stage + u * 0.2f, fill);

        // linh vật đội thắng; hòa thì mọi người cùng đứng trên sân khấu
        boolean draw = g.winner < 0;
        int count = 0;
        for (int i = 0; i < g.players.size(); i++) {
            if (draw || g.players.get(i).team == g.winner) count++;
        }
        float size = u * (draw ? 2.1f : 3f), gap = u * (draw ? 1.5f : 2.3f);
        int shown = 0;
        for (int i = 0; i < g.players.size(); i++) {
            Player p = g.players.get(i);
            if (!draw && p.team != g.winner) continue;
            float ax = mid + (shown - (count - 1) / 2f) * gap;
            float jump = draw ? 0f : Math.abs((float) Math.sin(g.endT * 4 + shown * 1.3f));
            softShadow(c, ax, stage, size * (0.26f - 0.07f * jump));
            drawAnimal(c, p.animal, Controls.DOWN, ax, stage - jump * u * 0.4f, size,
                    (float) Math.sin(g.endT * 4 + shown) * (draw ? 2f : 5f), 255);
            shown++;
        }

        // hoa giấy
        for (int i = 0; i < CONFETTI; i++) {
            float x = confX[i] * w + (float) Math.sin(g.endT * 3 + i) * u * 0.2f;
            float y = (confY[i] * h + g.endT * u * confSpeed[i]) % h;
            fill.setColor(FESTIVE[i % FESTIVE.length]);
            if (i % 3 == 0) {
                c.drawCircle(x, y, u * 0.08f, fill);
            } else {
                c.save();
                c.rotate(g.endT * 220 + i * 37, x, y);
                c.drawRect(x - u * 0.12f, y - u * 0.055f, x + u * 0.12f, y + u * 0.055f, fill);
                c.restore();
            }
        }

        int color = draw ? GOLD : TEAM_COLOR[g.winner % TEAM_COLOR.length];
        banner(c, endTitle, mid, u * 1.9f, u * 1.05f, color, WHITE);

        glossyCard(c, mid - u * 4.6f, u * 7.05f, u * 9.2f, u * (0.35f + 0.65f * g.teamCount), CARD_BLUE,
                0xFF9FD4FF, u);
        text.setColor(WHITE);
        for (int t = 0; t < g.teamCount; t++) {
            drawFit(c, endLines[t], mid, u * 7.7f + t * u * 0.65f, u * 0.45f, u * 8.6f);
        }
        if (g.endT >= 1f) {
            drawPill(c, g, "A: chơi ván mới      B: về menu", mid, u * 10f, u * 9f, u * 0.95f, true, u);
        }
    }

    // ================= Chữ và màu =================

    private void banner(Canvas c, String s, float x, float y, float size, int color, int outline) {
        textStroke.setTextSize(size);
        textStroke.setStrokeWidth(size * 0.3f);
        textStroke.setColor(NAVY);
        c.drawText(s, x, y + size * 0.43f, textStroke);
        textStroke.setStrokeWidth(size * 0.17f);
        textStroke.setColor(outline);
        c.drawText(s, x, y + size * 0.35f, textStroke);
        text.setTextSize(size);
        text.setColor(color);
        c.drawText(s, x, y + size * 0.35f, text);
    }

    /** Vẽ chữ bằng màu hiện tại của text, tự thu nhỏ nếu rộng hơn maxW. */
    private void drawFit(Canvas c, String s, float x, float y, float size, float maxW) {
        text.setTextSize(size);
        float width = text.measureText(s);
        if (width > maxW && width > 0) text.setTextSize(size * maxW / width);
        c.drawText(s, x, y, text);
    }

    /** Chữ canh giữa có viền, tự thu nhỏ nếu rộng hơn maxW. */
    private void outlinedFit(Canvas c, String s, float x, float y, float size, float maxW, int color, int outline) {
        text.setTextSize(size);
        float width = text.measureText(s);
        if (width > maxW && width > 0) size *= maxW / width;
        textStroke.setTextSize(size);
        textStroke.setStrokeWidth(size * 0.18f);
        textStroke.setColor(outline);
        c.drawText(s, x, y, textStroke);
        text.setTextSize(size);
        text.setColor(color);
        c.drawText(s, x, y, text);
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (Math.max(0, Math.min(255, alpha)) << 24);
    }
}
