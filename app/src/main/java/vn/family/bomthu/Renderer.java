package vn.family.bomthu;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Random;

/** Vẽ mọi thứ bằng hình khối đơn giản theo phong cách chibi, không dùng file ảnh. */
final class Renderer {
    // Màu theo người chơi / đội
    private static final int[] SLOT_COLOR = {0xFFFF5D73, 0xFF4D96FF};
    private static final int[] TEAM_COLOR = {0xFFFF5D73, 0xFF4D96FF, 0xFF2EC4B6, 0xFFFFA62B};
    private static final int[] BOX_COLOR = {0xFFFF8FAB, 0xFFFFD166, 0xFF7BDFF2, 0xFFB9A3F5};
    private static final int[][] ANIMAL = {
            // thân, viền, phần sáng (tai trong / mõm / bụng)
            {0xFFFFB347, 0xFFC9762A, 0xFFFFE0B8},
            {0xFFB07A4F, 0xFF7A5232, 0xFFE8CBA8},
            {0xFFF7F2FA, 0xFFB7A9C2, 0xFFF8B8C8},
            {0xFF7CCB7A, 0xFF3F8F4A, 0xFFCFF2B6},
    };

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bmp = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Path path = new Path();
    private final RectF r = new RectF();
    private final ArrayList<Player> order = new ArrayList<>();
    private final Comparator<Player> byY = new Comparator<Player>() {
        @Override public int compare(Player a, Player b) { return Float.compare(a.py(), b.py()); }
    };

    private Bitmap floor;
    private int lastW, lastH;
    private float T, ox, oy;
    private LinearGradient sky;

    private final String version;

    Renderer(String version) {
        this.version = version == null ? "" : version;
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        text.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        text.setTextAlign(Paint.Align.CENTER);
        textStroke.setTypeface(text.getTypeface());
        textStroke.setTextAlign(Paint.Align.CENTER);
        textStroke.setStyle(Paint.Style.STROKE);
        textStroke.setStrokeJoin(Paint.Join.ROUND);
    }

    // ================= Bố cục =================

    private void layout(int w, int h) {
        if (w == lastW && h == lastH && floor != null) return;
        lastW = w;
        lastH = h;
        T = (float) Math.floor(Math.min(h / (float) Game.ROWS, w * 0.68f / Game.COLS));
        ox = (float) Math.floor((w - Game.COLS * T) / 2f);
        oy = (float) Math.floor((h - Game.ROWS * T) / 2f);
        sky = new LinearGradient(0, 0, 0, h, 0xFFBDE7F4, 0xFFFDF3E1, Shader.TileMode.CLAMP);
        buildFloor();
    }

    /** Cỏ và tường không bao giờ đổi nên vẽ sẵn một lần vào ảnh nền. */
    private void buildFloor() {
        int bw = (int) (Game.COLS * T), bh = (int) (Game.ROWS * T);
        if (floor != null) floor.recycle();
        floor = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(floor);
        Random rnd = new Random(3);
        for (int x = 0; x < Game.COLS; x++) {
            for (int y = 0; y < Game.ROWS; y++) {
                float l = x * T, t = y * T;
                fill.setColor(((x + y) & 1) == 0 ? 0xFF9BD77F : 0xFF8FCE74);
                c.drawRect(l, t, l + T, t + T, fill);
                if (rnd.nextFloat() < 0.18f) {
                    // hoa nhỏ trên cỏ
                    float fx = l + T * (0.2f + rnd.nextFloat() * 0.6f), fy = t + T * (0.2f + rnd.nextFloat() * 0.6f);
                    fill.setColor(rnd.nextBoolean() ? 0xFFFFFFFF : 0xFFFFE066);
                    for (int k = 0; k < 4; k++) {
                        c.drawCircle(fx + (float) Math.cos(k * Math.PI / 2) * T * 0.04f,
                                fy + (float) Math.sin(k * Math.PI / 2) * T * 0.04f, T * 0.035f, fill);
                    }
                    fill.setColor(0xFFFF9F1C);
                    c.drawCircle(fx, fy, T * 0.025f, fill);
                }
            }
        }
        for (int x = 0; x < Game.COLS; x++) {
            for (int y = 0; y < Game.ROWS; y++) {
                boolean border = x == 0 || y == 0 || x == Game.COLS - 1 || y == Game.ROWS - 1;
                boolean pillar = !border && x % 2 == 0 && y % 2 == 0;
                if (border) drawHedge(c, x * T, y * T, rnd);
                else if (pillar) drawStone(c, x * T, y * T);
            }
        }
    }

    private void drawHedge(Canvas c, float l, float t, Random rnd) {
        fill.setColor(0xFF2F7D4F);
        r.set(l + T * 0.02f, t + T * 0.06f, l + T * 0.98f, t + T);
        c.drawRoundRect(r, T * 0.25f, T * 0.25f, fill);
        fill.setColor(0xFF3F9A61);
        r.set(l + T * 0.02f, t + T * 0.02f, l + T * 0.98f, t + T * 0.86f);
        c.drawRoundRect(r, T * 0.25f, T * 0.25f, fill);
        fill.setColor(0xFF5BB87A);
        for (int k = 0; k < 3; k++) {
            c.drawCircle(l + T * (0.25f + rnd.nextFloat() * 0.5f), t + T * (0.2f + rnd.nextFloat() * 0.4f),
                    T * (0.09f + rnd.nextFloat() * 0.06f), fill);
        }
    }

    private void drawStone(Canvas c, float l, float t) {
        fill.setColor(0xFF7D8A99);
        r.set(l + T * 0.05f, t + T * 0.1f, l + T * 0.95f, t + T * 0.98f);
        c.drawRoundRect(r, T * 0.18f, T * 0.18f, fill);
        fill.setColor(0xFFA7B4C2);
        r.set(l + T * 0.05f, t + T * 0.04f, l + T * 0.95f, t + T * 0.84f);
        c.drawRoundRect(r, T * 0.18f, T * 0.18f, fill);
        fill.setColor(0xFFC9D3DD);
        r.set(l + T * 0.16f, t + T * 0.12f, l + T * 0.6f, t + T * 0.3f);
        c.drawRoundRect(r, T * 0.08f, T * 0.08f, fill);
    }

    // ================= Vẽ chính =================

    void draw(Canvas c, Game g) {
        int w = c.getWidth(), h = c.getHeight();
        layout(w, h);
        fill.setShader(sky);
        c.drawRect(0, 0, w, h, fill);
        fill.setShader(null);

        if (g.state == Game.S_MENU || g.state == Game.S_JOIN) {
            drawMenu(c, g, w, h);
            return;
        }

        c.save();
        if (g.shake > 0) {
            float k = g.shake * T * 0.25f;
            c.translate((float) Math.sin(g.time * 90) * k, (float) Math.cos(g.time * 77) * k);
        }
        c.drawBitmap(floor, ox, oy, bmp);
        drawBoard(c, g);
        drawBombs(c, g);
        drawFlames(c, g);
        order.clear();
        order.addAll(g.players);
        Collections.sort(order, byY);
        for (Player p : order) drawPlayer(c, g, p);
        c.restore();

        drawHud(c, g, w, h);

        if (g.state == Game.S_PLAY && g.ready > 0) {
            String s = g.ready > 0.6f ? "Sẵn sàng…" : "Bắt đầu!";
            banner(c, s, w / 2f, h / 2f, T * 1.1f, 0xFFFFFFFF, 0xFF2B2D42);
        } else if (g.state == Game.S_PLAY && g.roundLeft < Game.RAIN_TIME && g.roundLeft > Game.RAIN_TIME - 2.5f) {
            banner(c, "Mưa bom!", w / 2f, h / 2f, T * 1.1f, 0xFFFFD166, 0xFFB5179E);
        }
        if (g.state == Game.S_PAUSE) drawPause(c, g, w, h);
        if (g.state == Game.S_END) drawEnd(c, g, w, h);
    }

    private float cx(float x) { return ox + (x + 0.5f) * T; }

    private float cy(float y) { return oy + (y + 0.5f) * T; }

    private void drawBoard(Canvas c, Game g) {
        for (int x = 1; x < Game.COLS - 1; x++) {
            for (int y = 1; y < Game.ROWS - 1; y++) {
                int it = g.item[x][y];
                if (it != Game.IT_NONE && g.cell[x][y] == Game.EMPTY) {
                    float bob = (float) Math.sin(g.time * 3 + x + y) * T * 0.05f;
                    drawItem(c, it, cx(x), cy(y) + bob, T);
                }
                if (g.cell[x][y] == Game.BOX) {
                    float k = g.burn[x][y] > 0 ? g.burn[x][y] / Game.BURN_TIME : 1f;
                    drawGift(c, cx(x), cy(y), T * (0.55f + 0.45f * k), BOX_COLOR[g.boxColor[x][y]], g.burn[x][y] > 0);
                }
            }
        }
    }

    private void drawGift(Canvas c, float x, float y, float s, int color, boolean burning) {
        float h = s * 0.44f;
        fill.setColor(0x33000000);
        c.drawOval(x - h, y + h * 0.75f, x + h, y + h * 1.1f, fill);
        fill.setColor(darker(color, 0.78f));
        r.set(x - h, y - h + s * 0.08f, x + h, y + h);
        c.drawRoundRect(r, s * 0.12f, s * 0.12f, fill);
        fill.setColor(color);
        r.set(x - h, y - h, x + h, y + h - s * 0.1f);
        c.drawRoundRect(r, s * 0.12f, s * 0.12f, fill);
        fill.setColor(0xF0FFFFFF);
        c.drawRect(x - s * 0.07f, y - h, x + s * 0.07f, y + h, fill);
        c.drawRect(x - h, y - s * 0.12f, x + h, y + s * 0.0f, fill);
        // nơ
        c.drawCircle(x - s * 0.12f, y - h - s * 0.02f, s * 0.09f, fill);
        c.drawCircle(x + s * 0.12f, y - h - s * 0.02f, s * 0.09f, fill);
        fill.setColor(darker(color, 0.65f));
        c.drawCircle(x, y - h, s * 0.05f, fill);
        if (burning) {
            fill.setColor(0x88FFFFFF);
            r.set(x - h, y - h, x + h, y + h);
            c.drawRoundRect(r, s * 0.12f, s * 0.12f, fill);
        }
    }

    private void drawItem(Canvas c, int it, float x, float y, float s) {
        int ring = it == Game.IT_BOMB ? 0xFF4D96FF : it == Game.IT_FIRE ? 0xFFFF7B54 : 0xFFFFC300;
        fill.setColor(0x30000000);
        c.drawOval(x - s * 0.28f, y + s * 0.28f, x + s * 0.28f, y + s * 0.4f, fill);
        fill.setColor(0xE6FFFFFF);
        c.drawCircle(x, y, s * 0.34f, fill);
        stroke.setColor(ring);
        stroke.setStrokeWidth(s * 0.06f);
        c.drawCircle(x, y, s * 0.34f, stroke);
        drawItemIcon(c, it, x, y, s * 0.8f);
        fill.setColor(0xB0FFFFFF);
        c.drawCircle(x - s * 0.14f, y - s * 0.16f, s * 0.06f, fill);
    }

    private void drawItemIcon(Canvas c, int it, float x, float y, float s) {
        if (it == Game.IT_BOMB) {
            fill.setColor(0xFF2B2D42);
            c.drawCircle(x, y + s * 0.04f, s * 0.2f, fill);
            stroke.setColor(0xFF8D6E63);
            stroke.setStrokeWidth(s * 0.05f);
            c.drawLine(x + s * 0.1f, y - s * 0.12f, x + s * 0.2f, y - s * 0.24f, stroke);
            fill.setColor(0xFFFFD166);
            c.drawCircle(x + s * 0.22f, y - s * 0.26f, s * 0.06f, fill);
        } else if (it == Game.IT_FIRE) {
            flamePath(x, y + s * 0.05f, s * 0.5f);
            fill.setColor(0xFFFF7B54);
            c.drawPath(path, fill);
            flamePath(x, y + s * 0.12f, s * 0.28f);
            fill.setColor(0xFFFFD166);
            c.drawPath(path, fill);
        } else {
            path.reset();
            path.moveTo(x + s * 0.06f, y - s * 0.3f);
            path.lineTo(x - s * 0.16f, y + s * 0.04f);
            path.lineTo(x - s * 0.01f, y + s * 0.04f);
            path.lineTo(x - s * 0.08f, y + s * 0.3f);
            path.lineTo(x + s * 0.18f, y - s * 0.06f);
            path.lineTo(x + s * 0.03f, y - s * 0.06f);
            path.close();
            fill.setColor(0xFFFFC300);
            c.drawPath(path, fill);
            stroke.setColor(0xFFE08E00);
            stroke.setStrokeWidth(s * 0.03f);
            c.drawPath(path, stroke);
        }
    }

    private void flamePath(float x, float y, float s) {
        path.reset();
        path.moveTo(x, y - s * 0.55f);
        path.cubicTo(x + s * 0.45f, y - s * 0.1f, x + s * 0.4f, y + s * 0.4f, x, y + s * 0.4f);
        path.cubicTo(x - s * 0.4f, y + s * 0.4f, x - s * 0.45f, y - s * 0.1f, x, y - s * 0.55f);
        path.close();
    }

    private void drawBombs(Canvas c, Game g) {
        for (Game.Bomb b : g.bombs) {
            float x = cx(b.x), y = cy(b.y);
            float drop = b.fall > 0 ? b.fall * T * 6f : 0f;
            float age = Game.BOMB_TIME - b.t;
            float pulse = 1f + 0.07f * (float) Math.sin(g.time * (8 + age * 6));
            float rad = T * 0.32f * pulse;
            fill.setColor(0x40000000);
            float sh = b.fall > 0 ? 0.5f + 0.5f * (1 - b.fall / 0.5f) : 1f;
            c.drawOval(x - rad * sh, y + rad * 0.7f, x + rad * sh, y + rad * 1.05f, fill);
            y -= drop;
            int team = b.owner.team;
            int band = team < 0 ? 0xFF9E9E9E : TEAM_COLOR[team % TEAM_COLOR.length];
            boolean flash = b.t < 0.7f && ((int) (g.time * 14) & 1) == 0;
            fill.setColor(flash ? 0xFFE63946 : 0xFF2B2D42);
            c.drawCircle(x, y, rad, fill);
            stroke.setColor(band);
            stroke.setStrokeWidth(rad * 0.28f);
            c.drawArc(x - rad * 0.86f, y - rad * 0.86f, x + rad * 0.86f, y + rad * 0.86f, 200, 140, false, stroke);
            fill.setColor(0x99FFFFFF);
            c.drawCircle(x - rad * 0.38f, y - rad * 0.38f, rad * 0.18f, fill);
            // ngòi nổ và tia lửa
            stroke.setColor(0xFF8D6E63);
            stroke.setStrokeWidth(T * 0.05f);
            c.drawLine(x + rad * 0.5f, y - rad * 0.7f, x + rad * 0.85f, y - rad * 1.15f, stroke);
            float sp = T * (0.07f + 0.03f * (float) Math.sin(g.time * 40 + b.x));
            fill.setColor(0xFFFFD166);
            c.drawCircle(x + rad * 0.9f, y - rad * 1.2f, sp, fill);
            fill.setColor(0xFFFFFFFF);
            c.drawCircle(x + rad * 0.9f, y - rad * 1.2f, sp * 0.45f, fill);
        }
    }

    private void drawFlames(Canvas c, Game g) {
        for (int x = 0; x < Game.COLS; x++) {
            for (int y = 0; y < Game.ROWS; y++) {
                float f = g.flame[x][y];
                if (f <= 0) continue;
                float p = 1f - f / Game.FLAME_TIME;
                float k = p < 0.15f ? p / 0.15f : 1f - (p - 0.15f) / 0.85f * 0.55f;
                int shape = g.flameShape[x][y];
                float px = cx(x), py = cy(y);
                int[] cols = {0xFFFF7B54, 0xFFFFD166, 0xFFFFF8E1};
                float[] wid = {0.78f, 0.5f, 0.22f};
                for (int layer = 0; layer < 3; layer++) {
                    fill.setColor(cols[layer]);
                    float hw = T * wid[layer] * k * 0.5f;
                    if ((shape & 1) != 0) {
                        r.set(px - T * 0.5f, py - hw, px + T * 0.5f, py + hw);
                        c.drawRoundRect(r, hw, hw, fill);
                    }
                    if ((shape & 2) != 0) {
                        r.set(px - hw, py - T * 0.5f, px + hw, py + T * 0.5f);
                        c.drawRoundRect(r, hw, hw, fill);
                    }
                    if ((shape & 4) != 0) c.drawCircle(px, py, hw * 1.35f, fill);
                }
                // lấp lánh như pháo hoa
                fill.setColor(0xFFFFFFFF);
                for (int s = 0; s < 2; s++) {
                    double a = (x * 7 + y * 13 + s * 3) + g.time * 9;
                    c.drawCircle(px + (float) Math.cos(a) * T * 0.3f * k, py + (float) Math.sin(a * 1.3) * T * 0.3f * k,
                            T * 0.035f, fill);
                }
            }
        }
    }

    private void drawPlayer(Canvas c, Game g, Player p) {
        if (p.state == Player.DEAD) {
            // linh hồn bay lên rồi biến mất
            if (p.goneT > 1.2f) return;
            float a = 1f - p.goneT / 1.2f;
            drawAnimal(c, p.animal, cx(p.px()), cy(p.py()) - p.goneT * T * 0.8f, T, Controls.DOWN, 0, (int) (a * 140), true);
            return;
        }
        float x = cx(p.px()), y = cy(p.py());
        int alpha = p.invuln > 0 && ((int) (g.time * 12) & 1) == 0 ? 110 : 255;
        fill.setColor(0x38000000);
        c.drawOval(x - T * 0.3f, y + T * 0.28f, x + T * 0.3f, y + T * 0.42f, fill);
        float bounce = p.moving ? -Math.abs((float) Math.sin(p.walk)) * T * 0.07f : 0f;
        float wob = p.state == Player.TRAPPED ? (float) Math.sin(p.walk * 2) * T * 0.04f : 0f;
        drawAnimal(c, p.animal, x + wob, y + bounce, T, p.facing, p.walk, alpha, false);

        if (!p.isBot()) {
            // nhãn số người chơi trên đầu
            float ly = y + bounce - T * 0.78f;
            fill.setColor(SLOT_COLOR[p.slot]);
            r.set(x - T * 0.17f, ly - T * 0.15f, x + T * 0.17f, ly + T * 0.15f);
            c.drawRoundRect(r, T * 0.1f, T * 0.1f, fill);
            path.reset();
            path.moveTo(x - T * 0.07f, ly + T * 0.14f);
            path.lineTo(x + T * 0.07f, ly + T * 0.14f);
            path.lineTo(x, ly + T * 0.23f);
            path.close();
            c.drawPath(path, fill);
            text.setColor(0xFFFFFFFF);
            text.setTextSize(T * 0.24f);
            c.drawText(String.valueOf(p.slot + 1), x, ly + T * 0.085f, text);
        }

        if (p.state == Player.TRAPPED) {
            // bong bóng nhốt
            float br = T * 0.52f;
            fill.setColor(0x6687E3FF);
            c.drawCircle(x, y - T * 0.05f, br, fill);
            stroke.setColor(0xCCFFFFFF);
            stroke.setStrokeWidth(T * 0.04f);
            c.drawCircle(x, y - T * 0.05f, br, stroke);
            c.drawArc(x - br * 0.75f, y - T * 0.05f - br * 0.75f, x + br * 0.75f, y - T * 0.05f + br * 0.75f,
                    200, 50, false, stroke);
            stroke.setColor(0xFFFF5D73);
            stroke.setStrokeWidth(T * 0.06f);
            float left = Math.max(0, p.trap / Game.TRAP_TIME);
            c.drawArc(x - br - T * 0.05f, y - T * 0.1f - br, x + br + T * 0.05f, y + br, -90, 360 * left, false, stroke);
        }
    }

    /** Vẽ con vật chibi. (x, y) là tâm ô, s là kích thước ô. */
    private void drawAnimal(Canvas c, int a, float x, float y, float s, int facing, float walk, int alpha, boolean ghost) {
        int body = ANIMAL[a][0], line = ANIMAL[a][1], light = ANIMAL[a][2];
        float hr = s * 0.3f, hx = x, hy = y - s * 0.16f;
        float ex = facing == Controls.LEFT ? -hr * 0.18f : facing == Controls.RIGHT ? hr * 0.18f : 0f;
        stroke.setStrokeWidth(s * 0.03f);
        stroke.setColor(withAlpha(line, alpha));

        // chân
        float step = (float) Math.sin(walk) * s * 0.04f;
        fill.setColor(withAlpha(line, alpha));
        if (!ghost) {
            c.drawOval(x - s * 0.17f, y + s * 0.22f + step, x - s * 0.03f, y + s * 0.32f + step, fill);
            c.drawOval(x + s * 0.03f, y + s * 0.22f - step, x + s * 0.17f, y + s * 0.32f - step, fill);
        }
        // thân
        fill.setColor(withAlpha(body, alpha));
        r.set(x - s * 0.21f, y - s * 0.02f, x + s * 0.21f, y + s * 0.3f);
        c.drawOval(r, fill);
        c.drawOval(r, stroke);
        fill.setColor(withAlpha(light, alpha));
        c.drawOval(x - s * 0.11f, y + s * 0.06f, x + s * 0.11f, y + s * 0.26f, fill);

        // tai
        fill.setColor(withAlpha(body, alpha));
        if (a == Player.CAT) {
            for (int sgn = -1; sgn <= 1; sgn += 2) {
                path.reset();
                path.moveTo(hx + sgn * hr * 0.95f, hy - hr * 0.15f);
                path.lineTo(hx + sgn * hr * 0.75f, hy - hr * 1.15f);
                path.lineTo(hx + sgn * hr * 0.15f, hy - hr * 0.75f);
                path.close();
                c.drawPath(path, fill);
                c.drawPath(path, stroke);
                path.reset();
                path.moveTo(hx + sgn * hr * 0.78f, hy - hr * 0.35f);
                path.lineTo(hx + sgn * hr * 0.7f, hy - hr * 0.9f);
                path.lineTo(hx + sgn * hr * 0.35f, hy - hr * 0.68f);
                path.close();
                fill.setColor(withAlpha(light, alpha));
                c.drawPath(path, fill);
                fill.setColor(withAlpha(body, alpha));
            }
        } else if (a == Player.BEAR) {
            for (int sgn = -1; sgn <= 1; sgn += 2) {
                c.drawCircle(hx + sgn * hr * 0.75f, hy - hr * 0.72f, hr * 0.34f, fill);
                c.drawCircle(hx + sgn * hr * 0.75f, hy - hr * 0.72f, hr * 0.34f, stroke);
                fill.setColor(withAlpha(light, alpha));
                c.drawCircle(hx + sgn * hr * 0.75f, hy - hr * 0.72f, hr * 0.18f, fill);
                fill.setColor(withAlpha(body, alpha));
            }
        } else if (a == Player.RABBIT) {
            for (int sgn = -1; sgn <= 1; sgn += 2) {
                float earX = hx + sgn * hr * 0.4f, flop = sgn * (float) Math.sin(walk) * hr * 0.06f;
                r.set(earX - hr * 0.2f + flop, hy - hr * 1.95f, earX + hr * 0.2f + flop, hy - hr * 0.55f);
                c.drawOval(r, fill);
                c.drawOval(r, stroke);
                fill.setColor(withAlpha(light, alpha));
                r.inset(hr * 0.08f, hr * 0.15f);
                c.drawOval(r, fill);
                fill.setColor(withAlpha(body, alpha));
            }
        }
        // đầu
        c.drawCircle(hx, hy, hr, fill);
        c.drawCircle(hx, hy, hr, stroke);
        if (a == Player.FROG) {
            for (int sgn = -1; sgn <= 1; sgn += 2) {
                c.drawCircle(hx + sgn * hr * 0.5f, hy - hr * 0.78f, hr * 0.36f, fill);
                c.drawCircle(hx + sgn * hr * 0.5f, hy - hr * 0.78f, hr * 0.36f, stroke);
            }
        }

        if (facing == Controls.UP && !ghost) {
            // quay lưng: chỉ vẽ một đường gáy nhỏ
            stroke.setColor(withAlpha(line, alpha / 2));
            c.drawArc(hx - hr * 0.5f, hy, hx + hr * 0.5f, hy + hr * 0.7f, 20, 140, false, stroke);
            if (a == Player.RABBIT || a == Player.BEAR) {
                fill.setColor(withAlpha(a == Player.RABBIT ? 0xFFFFFFFF : body, alpha));
                c.drawCircle(x, y + s * 0.24f, s * 0.06f, fill);
            }
            return;
        }

        // mắt
        fill.setColor(withAlpha(0xFF2B2D42, alpha));
        float eyeY = a == Player.FROG ? hy - hr * 0.8f : hy - hr * 0.02f;
        float eyeDx = a == Player.FROG ? hr * 0.5f : hr * 0.4f;
        float eyeR = hr * (a == Player.FROG ? 0.15f : 0.13f);
        if (ghost) {
            stroke.setColor(withAlpha(0xFF2B2D42, alpha));
            for (int sgn = -1; sgn <= 1; sgn += 2) {
                float exx = hx + sgn * eyeDx;
                c.drawLine(exx - eyeR, eyeY - eyeR, exx + eyeR, eyeY + eyeR, stroke);
                c.drawLine(exx - eyeR, eyeY + eyeR, exx + eyeR, eyeY - eyeR, stroke);
            }
        } else {
            for (int sgn = -1; sgn <= 1; sgn += 2) {
                c.drawCircle(hx + sgn * eyeDx + ex, eyeY, eyeR, fill);
            }
            fill.setColor(withAlpha(0xFFFFFFFF, alpha));
            for (int sgn = -1; sgn <= 1; sgn += 2) {
                c.drawCircle(hx + sgn * eyeDx + ex - eyeR * 0.3f, eyeY - eyeR * 0.35f, eyeR * 0.38f, fill);
            }
        }
        // má hồng
        fill.setColor(withAlpha(0x66FF6B8B, alpha));
        for (int sgn = -1; sgn <= 1; sgn += 2) {
            c.drawCircle(hx + sgn * hr * 0.62f + ex, hy + hr * 0.3f, hr * 0.14f, fill);
        }
        // mõm / mũi / miệng
        float mx = hx + ex, my = hy + hr * 0.28f;
        if (a == Player.BEAR) {
            fill.setColor(withAlpha(light, alpha));
            c.drawOval(mx - hr * 0.3f, my - hr * 0.2f, mx + hr * 0.3f, my + hr * 0.22f, fill);
            fill.setColor(withAlpha(0xFF3E2723, alpha));
            c.drawOval(mx - hr * 0.1f, my - hr * 0.14f, mx + hr * 0.1f, my - hr * 0.02f, fill);
        } else if (a != Player.FROG) {
            fill.setColor(withAlpha(0xFFFF6B8B, alpha));
            c.drawCircle(mx, my - hr * 0.08f, hr * 0.07f, fill);
        }
        stroke.setColor(withAlpha(0xFF2B2D42, alpha));
        stroke.setStrokeWidth(s * 0.022f);
        if (a == Player.FROG) {
            c.drawArc(mx - hr * 0.35f, my - hr * 0.3f, mx + hr * 0.35f, my + hr * 0.15f, 20, 140, false, stroke);
        } else {
            c.drawArc(mx - hr * 0.16f, my - hr * 0.1f, mx, my + hr * 0.08f, 10, 160, false, stroke);
            c.drawArc(mx, my - hr * 0.1f, mx + hr * 0.16f, my + hr * 0.08f, 10, 160, false, stroke);
        }
        if (a == Player.CAT) {
            stroke.setStrokeWidth(s * 0.015f);
            for (int sgn = -1; sgn <= 1; sgn += 2) {
                c.drawLine(mx + sgn * hr * 0.3f, my - hr * 0.05f, mx + sgn * hr * 0.75f, my - hr * 0.12f, stroke);
                c.drawLine(mx + sgn * hr * 0.3f, my + hr * 0.04f, mx + sgn * hr * 0.75f, my + hr * 0.08f, stroke);
            }
        }
    }

    // ================= Bảng thông tin hai bên =================

    private void drawHud(Canvas c, Game g, int w, int h) {
        float panelW = ox;
        if (panelW < T * 2.2f) return;
        float pad = T * 0.25f;
        float rightX = ox + Game.COLS * T + pad;
        float cardW = panelW - pad * 2;

        // Đồng hồ
        int sec = (int) Math.ceil(g.roundLeft);
        String clock = (sec / 60) + ":" + (sec % 60 < 10 ? "0" : "") + (sec % 60);
        boolean rain = g.roundLeft < Game.RAIN_TIME;
        panel(c, rightX, pad, cardW, T * 1.5f, rain ? 0xFFFFE3EC : 0xF0FFFFFF, rain ? 0xFFB5179E : 0xFF2B2D42);
        text.setColor(rain && ((int) (g.time * 3) & 1) == 0 ? 0xFFB5179E : 0xFF2B2D42);
        text.setTextSize(T * 0.75f);
        c.drawText(clock, rightX + cardW / 2, pad + T * 0.95f, text);
        text.setTextSize(T * 0.26f);
        c.drawText(rain ? "Mưa bom!" : "Thời gian", rightX + cardW / 2, pad + T * 1.32f, text);

        float ly = pad, ry = pad + T * 1.5f + pad;
        for (Player p : g.players) {
            boolean left = p.slot == 0 || (p.slot == 1 && g.mode == Game.M_COOP);
            float x = left ? pad : rightX;
            float y = left ? ly : ry;
            float ch = T * 2.35f;
            if (y + ch > h) continue;
            drawCard(c, g, p, x, y, cardW, ch);
            if (left) ly += ch + pad; else ry += ch + pad;
        }
    }

    private void drawCard(Canvas c, Game g, Player p, float x, float y, float w, float h) {
        int col = p.isBot() ? TEAM_COLOR[p.team % TEAM_COLOR.length] : SLOT_COLOR[p.slot];
        panel(c, x, y, w, h, p.state == Player.DEAD ? 0xC0E0E0E0 : 0xF0FFFFFF, col);
        int alpha = p.state == Player.DEAD ? 110 : 255;
        drawAnimal(c, p.animal, x + T * 0.75f, y + T * 0.95f, T * 1.15f, Controls.DOWN, g.time * 3, alpha, p.state == Player.DEAD);

        text.setTextAlign(Paint.Align.LEFT);
        text.setColor(col);
        text.setTextSize(T * 0.3f);
        String name = p.isBot() ? Player.ANIMAL_NAME[p.animal] + " (máy)" : "Người " + (p.slot + 1);
        c.drawText(name, x + T * 1.45f, y + T * 0.5f, text);
        text.setColor(0xFF2B2D42);
        text.setTextSize(T * 0.24f);
        String status;
        if (p.state == Player.DEAD) status = "Thua rồi";
        else if (p.state == Player.TRAPPED) status = "Bị nhốt! " + (int) Math.ceil(p.trap) + "s";
        else status = Player.ANIMAL_NAME[p.animal];
        if (p.state == Player.TRAPPED) text.setColor(0xFFE63946);
        c.drawText(status, x + T * 1.45f, y + T * 0.85f, text);

        // chỉ số: bom, tầm nổ, tốc độ
        float iy = y + h - T * 0.55f;
        int spd = 1 + Math.round((p.speed - Player.BASE_SPEED) / Player.SPEED_STEP);
        int[] vals = {p.maxBombs, p.range, spd};
        int[] its = {Game.IT_BOMB, Game.IT_FIRE, Game.IT_SPEED};
        float step = (w - T * 0.3f) / 3f;
        for (int i = 0; i < 3; i++) {
            float ix = x + T * 0.45f + i * step;
            drawItemIcon(c, its[i], ix, iy, T * 0.75f);
            text.setColor(0xFF2B2D42);
            text.setTextSize(T * 0.3f);
            c.drawText("×" + vals[i], ix + T * 0.25f, iy + T * 0.11f, text);
        }
        text.setTextAlign(Paint.Align.CENTER);
    }

    private void panel(Canvas c, float x, float y, float w, float h, int bg, int border) {
        fill.setColor(0x22000000);
        r.set(x, y + T * 0.06f, x + w, y + h + T * 0.06f);
        c.drawRoundRect(r, T * 0.25f, T * 0.25f, fill);
        fill.setColor(bg);
        r.set(x, y, x + w, y + h);
        c.drawRoundRect(r, T * 0.25f, T * 0.25f, fill);
        stroke.setColor(border);
        stroke.setStrokeWidth(T * 0.05f);
        c.drawRoundRect(r, T * 0.25f, T * 0.25f, stroke);
    }

    // ================= Menu và các lớp phủ =================

    private void drawMenu(Canvas c, Game g, int w, int h) {
        // sân chơi mờ làm nền
        bmp.setAlpha(70);
        c.drawBitmap(floor, ox, oy, bmp);
        bmp.setAlpha(255);
        float u = h / 13f;

        banner(c, "BOM THÚ", w / 2f, u * 2.3f, u * 1.6f, 0xFFFFD166, 0xFF2B2D42);
        text.setColor(0xFF2B2D42);
        text.setTextSize(u * 0.38f);
        c.drawText("Đặt bom • Phá hộp quà • Nhặt đồ • Cứu bạn", w / 2f, u * 3.2f, text);

        // các con vật nhảy múa
        for (int i = 0; i < 4; i++) {
            float ax = w / 2f + (i - 1.5f) * u * 1.6f;
            float ay = u * 4.5f - Math.abs((float) Math.sin(g.time * 3 + i)) * u * 0.25f;
            fill.setColor(0x30000000);
            c.drawOval(ax - u * 0.35f, u * 4.5f + u * 0.32f, ax + u * 0.35f, u * 4.5f + u * 0.45f, fill);
            drawAnimal(c, i, ax, ay, u * 1.2f, Controls.DOWN, g.time * 6 + i, 255, false);
        }

        if (g.state == Game.S_JOIN) {
            drawVersion(c, w, h, u);
            panel(c, w / 2f - u * 5f, u * 6f, u * 10f, u * 4.6f, 0xF8FFFFFF, SLOT_COLOR[1]);
            text.setColor(SLOT_COLOR[1]);
            text.setTextSize(u * 0.6f);
            c.drawText("Người chơi 2", w / 2f, u * 7.1f, text);
            text.setColor(0xFF2B2D42);
            text.setTextSize(u * 0.42f);
            c.drawText("Bấm nút A trên tay cầm thứ hai", w / 2f, u * 8f, text);
            text.setTextSize(u * 0.34f);
            text.setColor(0xFF2E7D32);
            c.drawText("Người 1 (Mèo) đã sẵn sàng", w / 2f, u * 8.9f, text);
            text.setColor(0xFF6C757D);
            c.drawText("B: quay lại", w / 2f, u * 9.9f, text);
            return;
        }

        float top = u * 6f, itemH = u * 0.95f;
        for (int i = 0; i < Game.MENU.length; i++) {
            boolean sel = i == g.menuSel;
            float iy = top + i * (itemH + u * 0.18f);
            float iw = u * (sel ? 9.4f : 9f);
            fill.setColor(sel ? 0xFFFF8FAB : 0xEEFFFFFF);
            r.set(w / 2f - iw / 2, iy, w / 2f + iw / 2, iy + itemH);
            c.drawRoundRect(r, itemH / 2, itemH / 2, fill);
            stroke.setColor(sel ? 0xFFFFFFFF : 0x332B2D42);
            stroke.setStrokeWidth(u * 0.05f);
            c.drawRoundRect(r, itemH / 2, itemH / 2, stroke);
            String label = Game.MENU[i];
            if (i == Game.MENU_LEVEL) label += ":  < " + Game.LEVEL[g.difficulty] + " >";
            text.setColor(sel ? 0xFFFFFFFF : 0xFF2B2D42);
            text.setTextSize(u * 0.42f);
            c.drawText(label, w / 2f, iy + itemH * 0.65f, text);
        }
        text.setColor(0xFF495057);
        text.setTextSize(u * 0.3f);
        c.drawText("Cần / D-pad: di chuyển   •   A: đặt bom   •   START: tạm dừng   •   B: quay lại",
                w / 2f, h - u * 0.5f, text);
        drawVersion(c, w, h, u);
    }

    private void drawVersion(Canvas c, int w, int h, float u) {
        if (version.isEmpty()) return;
        text.setTextAlign(Paint.Align.RIGHT);
        text.setColor(0x992B2D42);
        text.setTextSize(u * 0.28f);
        c.drawText("Bản " + version, w - u * 0.4f, u * 0.55f, text);
        text.setTextAlign(Paint.Align.CENTER);
    }

    private void drawPause(Canvas c, Game g, int w, int h) {
        fill.setColor(0x99000000);
        c.drawRect(0, 0, w, h, fill);
        float u = h / 13f;
        panel(c, w / 2f - u * 4.5f, u * 3.5f, u * 9f, u * 6f, 0xF8FFFFFF, 0xFF2B2D42);
        text.setColor(0xFF2B2D42);
        text.setTextSize(u * 0.7f);
        c.drawText("Tạm dừng", w / 2f, u * 4.7f, text);
        drawVersion(c, w, h, u);
        for (int i = 0; i < Game.PAUSE.length; i++) {
            boolean sel = i == g.pauseSel;
            float iy = u * 5.4f + i * u * 1.2f;
            fill.setColor(sel ? 0xFFFF8FAB : 0xFFF1F3F5);
            r.set(w / 2f - u * 3.6f, iy, w / 2f + u * 3.6f, iy + u * 0.95f);
            c.drawRoundRect(r, u * 0.47f, u * 0.47f, fill);
            text.setColor(sel ? 0xFFFFFFFF : 0xFF2B2D42);
            text.setTextSize(u * 0.42f);
            c.drawText(Game.PAUSE[i], w / 2f, iy + u * 0.62f, text);
        }
    }

    private void drawEnd(Canvas c, Game g, int w, int h) {
        fill.setColor(0x88000000);
        c.drawRect(0, 0, w, h, fill);
        float u = h / 13f;
        String title = g.winner < 0 ? "Hòa rồi!" : g.teamName[g.winner] + " thắng!";
        int col = g.winner < 0 ? 0xFFFFD166 : TEAM_COLOR[g.winner % TEAM_COLOR.length];
        // hoa giấy
        Random rnd = new Random(42);
        for (int i = 0; i < 60; i++) {
            float x = rnd.nextFloat() * w;
            float y = (rnd.nextFloat() * h + g.endT * u * (2 + rnd.nextFloat() * 3)) % h;
            fill.setColor(BOX_COLOR[i % 4]);
            c.drawCircle(x, y, u * 0.08f, fill);
        }
        banner(c, title, w / 2f, u * 4.6f, u * 1.0f, col, 0xFFFFFFFF);
        text.setColor(0xFFFFFFFF);
        text.setTextSize(u * 0.45f);
        for (int t = 0; t < g.teamCount; t++) {
            c.drawText(g.teamName[t] + ":  " + g.wins[t] + " ván thắng", w / 2f, u * 6.2f + t * u * 0.65f, text);
        }
        if (g.endT >= 1f) {
            text.setTextSize(u * 0.42f);
            text.setColor(0xFFFFD166);
            c.drawText("A: chơi ván mới      B: về menu", w / 2f, u * 9.6f, text);
        }
    }

    private void banner(Canvas c, String s, float x, float y, float size, int color, int outline) {
        textStroke.setTextSize(size);
        textStroke.setStrokeWidth(size * 0.16f);
        textStroke.setColor(outline);
        c.drawText(s, x, y + size * 0.35f, textStroke);
        text.setTextSize(size);
        text.setColor(color);
        c.drawText(s, x, y + size * 0.35f, text);
    }

    // ================= Tiện ích màu =================

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (Math.max(0, Math.min(255, alpha * (color >>> 24) / 255)) << 24);
    }

    private static int darker(int color, float k) {
        return Color.argb(Color.alpha(color), (int) (Color.red(color) * k), (int) (Color.green(color) * k),
                (int) (Color.blue(color) * k));
    }
}
