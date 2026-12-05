package vn.family.bomthu;

import java.util.ArrayDeque;

/**
 * Nhân vật do máy điều khiển. Mức độ "hiền" cho trẻ con:
 * luôn tránh bom, phá hộp, nhặt đồ, cứu đồng đội, thỉnh thoảng đứng ngơ ngác.
 */
final class Bot {
    static final float INF = 99f;
    private static final float SAFE_MARGIN = 0.25f;
    // Độ khó: [Dễ, Vừa]
    private static final float[] AGGRESSION = {0.3f, 0.6f};   // xác suất đặt bom khi thấy đối thủ
    private static final float[] REACT = {0.45f, 0.15f};      // chậm bao lâu mới nhận ra bom
    private static final float[] DAYDREAM = {0.02f, 0.008f};  // xác suất đứng ngơ ngác

    private Bot() {}

    static void think(Game g, Player p, float dt) {
        if (p.state != Player.ALIVE) { p.want = Controls.NONE; return; }
        p.bombCd -= dt;
        p.idle -= dt;
        if (p.moving) { p.want = Controls.NONE; return; }

        int x = p.cx, y = p.cy;
        int lv = g.difficulty;
        boolean hurry = g.roundLeft < 60f;
        Danger d = danger(g, -1, -1, 0);

        if (!d.safeSpot(x, y, 0f)) {
            // Phản xạ chậm một chút như người thật
            p.react += dt;
            if (p.react < REACT[lv]) { p.want = Controls.NONE; return; }
            int dir = escape(g, p, d);
            p.want = dir >= 0 ? dir : Controls.NONE;
            return;
        }
        p.react = 0f;
        if (p.idle > 0) { p.want = Controls.NONE; return; }

        if (p.bombCd <= 0 && p.active < p.maxBombs) {
            boolean box = nextToBox(g, x, y);
            boolean foe = foeInLine(g, p, x, y);
            if ((box && g.rnd.nextFloat() < 0.9f) || (foe && g.rnd.nextFloat() < (hurry ? 0.9f : AGGRESSION[lv]))) {
                if (escape(g, p, danger(g, x, y, p.range)) >= 0) {
                    g.placeBomb(p);
                    p.bombCd = 0.8f + g.rnd.nextFloat() * 0.8f;
                    p.want = Controls.NONE;
                    return;
                }
            }
            if (box || foe) p.bombCd = 0.35f;
        }

        if (!hurry && g.rnd.nextFloat() < DAYDREAM[lv]) {
            p.idle = 0.4f + g.rnd.nextFloat() * 0.6f;
            p.want = Controls.NONE;
            return;
        }
        p.want = seek(g, p, d, hurry);
    }

    /** Lửa trên từng ô: bắt đầu lúc start, tắt lúc end (giây, tính từ bây giờ). */
    static final class Danger {
        final float[][] start = new float[Game.COLS][Game.ROWS];
        final float[][] end = new float[Game.COLS][Game.ROWS];
        /** Có bom sắp nổ trúng ô này (không tính lửa đang cháy). */
        final boolean[][] future = new boolean[Game.COLS][Game.ROWS];

        /** Đứng yên ở ô này từ thời điểm t trở đi có an toàn không. */
        boolean safeSpot(int x, int y, float t) {
            return !future[x][y] && (start[x][y] >= INF || t > end[x][y] + SAFE_MARGIN);
        }

        /** Đi ngang qua ô này trong khoảng [a, b] có an toàn không. */
        boolean safePass(int x, int y, float a, float b) {
            if (start[x][y] >= INF) return true;
            return b + SAFE_MARGIN < start[x][y] || a > end[x][y] + SAFE_MARGIN;
        }
    }

    /** Bản đồ nguy hiểm, có thể thêm một quả bom giả định ở (ex, ey). */
    static Danger danger(Game g, int ex, int ey, int er) {
        Danger d = new Danger();
        for (int x = 0; x < Game.COLS; x++) {
            for (int y = 0; y < Game.ROWS; y++) {
                if (g.flame[x][y] > 0) {
                    d.start[x][y] = 0f;
                    d.end[x][y] = g.flame[x][y];
                } else {
                    d.start[x][y] = INF;
                    d.end[x][y] = -1f;
                }
            }
        }
        int n = g.bombs.size() + (ex >= 0 ? 1 : 0);
        int[] bx = new int[n], by = new int[n], br = new int[n];
        float[] bt = new float[n];
        for (int i = 0; i < g.bombs.size(); i++) {
            Game.Bomb b = g.bombs.get(i);
            bx[i] = b.x; by[i] = b.y; br[i] = b.range; bt[i] = Math.max(0, b.t);
        }
        if (ex >= 0) {
            bx[n - 1] = ex; by[n - 1] = ey; br[n - 1] = er; bt[n - 1] = Game.BOMB_TIME;
        }
        // Bom nổ dây chuyền: bom nằm trong tầm của quả nổ sớm hơn sẽ nổ theo
        for (int pass = 0; pass < 3; pass++) {
            float[][] hit = new float[Game.COLS][Game.ROWS];
            for (float[] row : hit) java.util.Arrays.fill(row, INF);
            for (int i = 0; i < n; i++) mark(g, hit, null, bx[i], by[i], br[i], bt[i], bx, by, n);
            boolean changed = false;
            for (int i = 0; i < n; i++) {
                if (hit[bx[i]][by[i]] < bt[i]) { bt[i] = hit[bx[i]][by[i]]; changed = true; }
            }
            if (!changed) break;
        }
        for (int i = 0; i < n; i++) mark(g, d.start, d, bx[i], by[i], br[i], bt[i], bx, by, n);
        return d;
    }

    private static void mark(Game g, float[][] s, Danger d, int x0, int y0, int r, float t,
                             int[] bx, int[] by, int n) {
        hit(s, d, x0, y0, t);
        for (int dir = 0; dir < 4; dir++) {
            for (int i = 1; i <= r; i++) {
                int x = x0 + Controls.DX[dir] * i, y = y0 + Controls.DY[dir] * i;
                if (!g.inside(x, y) || g.cell[x][y] == Game.WALL) break;
                // Hộp đang cháy sẽ biến mất, lửa của quả bom sau sẽ đi xuyên qua
                if (g.cell[x][y] == Game.BOX && g.burn[x][y] <= 0) break;
                hit(s, d, x, y, t);
                boolean bomb = false;
                for (int k = 0; k < n; k++) if (bx[k] == x && by[k] == y) { bomb = true; break; }
                if (bomb) break;
            }
        }
    }

    private static void hit(float[][] s, Danger d, int x, int y, float t) {
        s[x][y] = Math.min(s[x][y], t);
        if (d != null) {
            d.end[x][y] = Math.max(d.end[x][y], t + Game.FLAME_TIME);
            d.future[x][y] = true;
        }
    }

    /**
     * Hướng đi đầu tiên tới ô an toàn gần nhất, đi qua các ô chưa kịp nổ hoặc đã tắt lửa.
     * Trả về -1 nếu không có đường thoát; NONE nếu đứng yên là an toàn.
     */
    static int escape(Game g, Player p, Danger d) {
        int sx = p.cx, sy = p.cy;
        float step = 1f / p.speed;
        if (d.safeSpot(sx, sy, 0f)) return Controls.NONE;
        int[][] dist = new int[Game.COLS][Game.ROWS];
        int[][] first = new int[Game.COLS][Game.ROWS];
        for (int[] row : dist) java.util.Arrays.fill(row, -1);
        ArrayDeque<int[]> q = new ArrayDeque<>();
        dist[sx][sy] = 0;
        q.add(new int[]{sx, sy});
        while (!q.isEmpty()) {
            int[] c = q.poll();
            int cx = c[0], cy = c[1], k = dist[cx][cy];
            for (int dir = 0; dir < 4; dir++) {
                int x = cx + Controls.DX[dir], y = cy + Controls.DY[dir];
                if (!g.walkable(x, y) || dist[x][y] >= 0) continue;
                float arrive = (k + 1) * step;
                if (!d.safePass(x, y, arrive - step * 0.5f, arrive + step * 0.5f)) continue;
                dist[x][y] = k + 1;
                first[x][y] = k == 0 ? dir : first[cx][cy];
                if (d.safeSpot(x, y, arrive)) return first[x][y];
                q.add(new int[]{x, y});
            }
        }
        return -1;
    }

    /** Đi tới mục tiêu đáng giá nhất: đồ, đồng đội bị nhốt, đối thủ bị nhốt, đối thủ, hộp. */
    static int seek(Game g, Player p, Danger d, boolean hurry) {
        int sx = p.cx, sy = p.cy;
        int[][] dist = new int[Game.COLS][Game.ROWS];
        int[][] first = new int[Game.COLS][Game.ROWS];
        for (int[] row : dist) java.util.Arrays.fill(row, -1);
        ArrayDeque<int[]> q = new ArrayDeque<>();
        dist[sx][sy] = 0;
        first[sx][sy] = Controls.NONE;
        q.add(new int[]{sx, sy});

        float best = -1e9f;
        int bestDir = Controls.NONE;
        boolean canBomb = p.active < p.maxBombs;

        while (!q.isEmpty()) {
            int[] c = q.poll();
            int x = c[0], y = c[1], k = dist[x][y];

            float score = -1e9f;
            if (g.item[x][y] != Game.IT_NONE) score = Math.max(score, 12f);
            for (Player o : g.players) {
                if (o == p || o.state != Player.TRAPPED) continue;
                if (o.cx == x && o.cy == y) score = Math.max(score, o.team == p.team ? 16f : 13f);
            }
            if (canBomb && foeInLine(g, p, x, y)) score = Math.max(score, hurry ? 14f : 7f);
            if (canBomb && nextToBox(g, x, y)) score = Math.max(score, 5f);
            if (score > -1e8f) {
                score = score - k + g.rnd.nextFloat() * 1.5f;
                if (score > best) {
                    best = score;
                    bestDir = first[x][y];
                }
            }

            for (int dir = 0; dir < 4; dir++) {
                int nx = x + Controls.DX[dir], ny = y + Controls.DY[dir];
                if (!g.walkable(nx, ny) || dist[nx][ny] >= 0 || !d.safeSpot(nx, ny, 0f)) continue;
                dist[nx][ny] = k + 1;
                first[nx][ny] = k == 0 ? dir : first[x][y];
                q.add(new int[]{nx, ny});
            }
        }
        if (bestDir != Controls.NONE || best > -1e8f) return bestDir;

        // Không có mục tiêu: đi lang thang
        int start = g.rnd.nextInt(4);
        for (int i = 0; i < 4; i++) {
            int dir = (start + i) % 4;
            int nx = sx + Controls.DX[dir], ny = sy + Controls.DY[dir];
            if (g.walkable(nx, ny) && d.safeSpot(nx, ny, 0f)) return dir;
        }
        return Controls.NONE;
    }

    static boolean nextToBox(Game g, int x, int y) {
        for (int dir = 0; dir < 4; dir++) {
            int nx = x + Controls.DX[dir], ny = y + Controls.DY[dir];
            if (g.inside(nx, ny) && g.cell[nx][ny] == Game.BOX && g.burn[nx][ny] <= 0) return true;
        }
        return false;
    }

    /** Có đối thủ còn tự do nằm trong tầm nổ thẳng hàng tính từ ô (x, y) không. */
    static boolean foeInLine(Game g, Player p, int x, int y) {
        for (Player o : g.players) {
            if (o.team == p.team || o.state != Player.ALIVE) continue;
            int ox = o.tileX(), oy = o.tileY();
            if (ox == x && oy == y) return true;
            if (ox != x && oy != y) continue;
            int len = Math.abs(ox - x) + Math.abs(oy - y);
            if (len > p.range) continue;
            int sx = Integer.signum(ox - x), sy = Integer.signum(oy - y);
            boolean clear = true;
            for (int i = 1; i < len; i++) {
                if (g.cell[x + sx * i][y + sy * i] != Game.EMPTY) { clear = false; break; }
            }
            if (clear) return true;
        }
        return false;
    }
}
