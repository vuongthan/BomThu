package vn.family.bomthu;

import java.util.Arrays;

/**
 * Nhân vật do máy điều khiển. Mức độ "hiền" cho trẻ con:
 * luôn tránh bom, phá hộp, nhặt đồ, cứu đồng đội, thỉnh thoảng đứng ngơ ngác.
 */
final class Bot {
    static final float INF = 99f;
    /** escape() không tìm được đường thoát (khác với NONE: đứng yên là an toàn). */
    static final int NO_ESCAPE = -2;
    private static final float SAFE_MARGIN = 0.25f;
    private static final float REACT_SLACK = 0.1f;
    private static final float NO_SCORE = -1e9f;
    // Độ khó: [Dễ, Vừa]
    private static final float[] AGGRESSION = {0.3f, 0.6f};   // xác suất đặt bom khi thấy đối thủ
    private static final float[] REACT = {0.45f, 0.15f};      // chậm bao lâu mới nhận ra bom
    private static final float[] DAYDREAM = {0.02f, 0.008f};  // xác suất đứng ngơ ngác

    private Bot() {}

    /**
     * Vùng nhớ tính toán dùng lại để không tạo rác mỗi khung hình. Mỗi Game giữ một bản,
     * chỉ được dùng trong lúc cập nhật game đó (một luồng tại một thời điểm).
     */
    static final class Scratch {
        /** Nguy hiểm hiện tại, và nguy hiểm nếu đặt thêm một quả bom. */
        private final Danger now = new Danger(), what = new Danger();
        private final float[][] hit = new float[Game.COLS][Game.ROWS];
        // Tìm đường thoát và tìm mục tiêu dùng bộ nhớ riêng vì seek() gọi escape() giữa chừng
        private final Search escape = new Search(), seek = new Search();
        // Danh sách bom đang xét: vị trí nổ, tầm, giờ nổ, hướng và số ô trượt trước khi nổ
        private int[] bx = new int[0], by, br, bdir, bpath;
        private float[] bt;

        private void reserve(int n) {
            if (bx.length >= n) return;
            int size = Math.max(32, n * 2);
            bx = new int[size];
            by = new int[size];
            br = new int[size];
            bdir = new int[size];
            bpath = new int[size];
            bt = new float[size];
        }
    }

    /** Bộ nhớ cho một lần tìm theo chiều rộng; mỗi ô vào hàng đợi nhiều nhất một lần. */
    private static final class Search {
        final int[][] dist = new int[Game.COLS][Game.ROWS];
        final int[][] first = new int[Game.COLS][Game.ROWS];
        final int[] qx = new int[Game.COLS * Game.ROWS];
        final int[] qy = new int[Game.COLS * Game.ROWS];
        int head, tail;

        void begin(int x, int y) {
            for (int[] row : dist) Arrays.fill(row, -1);
            head = tail = 0;
            dist[x][y] = 0;
            first[x][y] = Controls.NONE;
            push(x, y);
        }

        void push(int x, int y) {
            qx[tail] = x;
            qy[tail] = y;
            tail++;
        }
    }

    static void think(Game g, Player p, float dt) {
        if (p.state != Player.ALIVE) { p.want = Controls.NONE; return; }
        p.bombCd -= dt;
        p.idle -= dt;
        // Đang đi thì chưa cần nghĩ: Player.update() gọi lại ngay khi tới ô
        if (p.moving) { p.want = Controls.NONE; return; }

        int x = p.cx, y = p.cy;
        int lv = g.difficulty;
        boolean hurry = g.roundLeft < 60f;
        Danger d = danger(g, -1, -1, 0, g.scratch.now);

        if (!d.safeSpot(x, y, 0f)) {
            // Phản xạ chậm một chút như người thật
            p.react += dt;
            if (p.react < REACT[lv]) { p.want = Controls.NONE; return; }
            int dir = escape(g, p, d, 0f);
            p.want = dir != NO_ESCAPE ? dir : lastResort(g, x, y, d);
            return;
        }
        p.react = 0f;
        if (p.idle > 0) { p.want = Controls.NONE; return; }

        if (p.bombCd <= 0 && p.active < p.maxBombs) {
            boolean box = nextToBox(g, x, y);
            boolean foe = foeInLine(g, p, x, y);
            if ((box && g.rnd.nextFloat() < 0.9f) || (foe && g.rnd.nextFloat() < (hurry ? 0.9f : AGGRESSION[lv]))) {
                if (canBombAt(g, p, x, y)) {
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

    /** Đặt bom ở ô (x, y) rồi còn kịp chạy không, kể cả thời gian phản xạ. */
    private static boolean canBombAt(Game g, Player p, int x, int y) {
        Danger d = danger(g, x, y, p.range, g.scratch.what);
        float react = REACT[g.difficulty], late = react + REACT_SLACK;
        // Ô đang đứng phải còn an toàn tới lúc rời đi (quả mới có thể bị bom sắp nổ kích theo)
        if (!d.safePass(x, y, 0f, late + 0.5f / p.speed)) return false;
        // Chừa dư một chút: đường thoát sát nút sẽ mất khi khung hình làm máy chạy trễ
        return escape(g, p, x, y, d, react) >= 0 && escape(g, p, x, y, d, late) >= 0;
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

    /** Bản đồ nguy hiểm ghi vào d, có thể thêm một quả bom giả định ở (ex, ey); ex < 0 là không thêm. */
    static Danger danger(Game g, int ex, int ey, int er, Danger d) {
        for (int x = 0; x < Game.COLS; x++) {
            for (int y = 0; y < Game.ROWS; y++) {
                if (g.flame[x][y] > 0) {
                    d.start[x][y] = 0f;
                    d.end[x][y] = g.flame[x][y];
                } else {
                    d.start[x][y] = INF;
                    d.end[x][y] = -1f;
                }
                d.future[x][y] = false;
            }
        }
        Scratch s = g.scratch;
        s.reserve(g.bombs.size() + 1);
        int n = 0;
        for (int i = 0; i < g.bombs.size(); i++) project(g, g.bombs.get(i), s, n++);
        if (ex >= 0) {
            s.bx[n] = ex;
            s.by[n] = ey;
            s.br[n] = er;
            s.bt[n] = Game.BOMB_TIME;
            s.bdir[n] = Controls.NONE;
            s.bpath[n] = 0;
            n++;
        }
        // Bom nổ dây chuyền: bom nằm trong tầm của quả nổ sớm hơn sẽ nổ theo, lan tới khi không đổi nữa
        boolean changed = true;
        for (int pass = 0; pass < n && changed; pass++) {
            for (float[] row : s.hit) Arrays.fill(row, INF);
            for (int i = 0; i < n; i++) mark(g, s, s.hit, null, i, n);
            changed = false;
            for (int i = 0; i < n; i++) {
                float t = s.hit[s.bx[i]][s.by[i]];
                if (t < s.bt[i]) { s.bt[i] = t; changed = true; }
            }
        }
        for (int i = 0; i < n; i++) {
            mark(g, s, d.start, d, i, n);
            // Cả đoạn đường quả bom bị đá lướt qua cũng nguy hiểm (nó có thể bị chặn lại giữa chừng)
            for (int k = 1; k <= s.bpath[i]; k++) {
                hit(d.start, d, s.bx[i] - Controls.DX[s.bdir[i]] * k, s.by[i] - Controls.DY[s.bdir[i]] * k, s.bt[i]);
            }
        }
        return d;
    }

    /** Ghi quả bom vào vị trí i; bom đang trượt thì đoán chỗ và giờ nó sẽ nổ. */
    private static void project(Game g, Game.Bomb b, Scratch s, int i) {
        int x = b.x, y = b.y, path = 0;
        float t = Math.max(0, b.t);
        if (b.slideDir != Controls.NONE) {
            while (path + 0.5f - b.slideProg <= t * Game.SLIDE_SPEED) {
                int nx = x + Controls.DX[b.slideDir], ny = y + Controls.DY[b.slideDir];
                if (!g.canSlideInto(nx, ny)) break;
                x = nx;
                y = ny;
                path++;
                float reach = Math.max(0, (path - b.slideProg) / Game.SLIDE_SPEED);
                if (g.flame[x][y] > reach) { // trượt vào lửa là nổ ngay
                    t = Math.min(t, reach);
                    break;
                }
            }
        }
        s.bx[i] = x;
        s.by[i] = y;
        s.br[i] = b.range;
        s.bt[i] = t;
        s.bdir[i] = b.slideDir;
        s.bpath[i] = path;
    }

    private static void mark(Game g, Scratch s, float[][] map, Danger d, int i, int n) {
        int x0 = s.bx[i], y0 = s.by[i];
        float t = s.bt[i];
        hit(map, d, x0, y0, t);
        for (int dir = 0; dir < 4; dir++) {
            for (int j = 1; j <= s.br[i]; j++) {
                int x = x0 + Controls.DX[dir] * j, y = y0 + Controls.DY[dir] * j;
                if (!g.inside(x, y) || g.cell[x][y] == Game.WALL) break;
                // Hộp đang cháy sẽ biến mất, lửa của quả bom sau sẽ đi xuyên qua
                if (g.cell[x][y] == Game.BOX && g.burn[x][y] <= 0) break;
                hit(map, d, x, y, t);
                boolean bomb = false;
                for (int k = 0; k < n; k++) if (s.bx[k] == x && s.by[k] == y) { bomb = true; break; }
                if (bomb) break;
            }
        }
    }

    private static void hit(float[][] map, Danger d, int x, int y, float t) {
        map[x][y] = Math.min(map[x][y], t);
        if (d != null) {
            d.end[x][y] = Math.max(d.end[x][y], t + Game.FLAME_TIME);
            d.future[x][y] = true;
        }
    }

    /** Đường thoát từ chỗ đang đứng. */
    static int escape(Game g, Player p, Danger d, float reactDelay) {
        return escape(g, p, p.cx, p.cy, d, reactDelay);
    }

    /**
     * Hướng đi đầu tiên từ ô (sx, sy) tới ô an toàn gần nhất, đi qua các ô chưa kịp nổ hoặc đã tắt lửa.
     * reactDelay là thời gian đứng chờ trước khi bắt đầu chạy.
     * Trả về NO_ESCAPE nếu không có đường thoát; NONE nếu đứng yên là an toàn.
     */
    private static int escape(Game g, Player p, int sx, int sy, Danger d, float reactDelay) {
        float step = 1f / p.speed;
        if (d.safeSpot(sx, sy, 0f)) return Controls.NONE;
        Search q = g.scratch.escape;
        q.begin(sx, sy);
        while (q.head < q.tail) {
            int cx = q.qx[q.head], cy = q.qy[q.head];
            q.head++;
            int k = q.dist[cx][cy];
            for (int dir = 0; dir < 4; dir++) {
                int x = cx + Controls.DX[dir], y = cy + Controls.DY[dir];
                if (!g.walkable(x, y) || q.dist[x][y] >= 0) continue;
                float arrive = reactDelay + (k + 1) * step;
                if (!d.safePass(x, y, arrive - step * 0.5f, arrive + step * 0.5f)) continue;
                q.dist[x][y] = k + 1;
                q.first[x][y] = k == 0 ? dir : q.first[cx][cy];
                if (d.safeSpot(x, y, arrive)) return q.first[x][y];
                q.push(x, y);
            }
        }
        return NO_ESCAPE;
    }

    /** Hết đường thoát: sang ô kề nổ muộn nhất (có thể được cứu bởi may mắn), còn hơn đứng chịu trận. */
    private static int lastResort(Game g, int x, int y, Danger d) {
        float best = d.start[x][y];
        int bestDir = Controls.NONE;
        for (int dir = 0; dir < 4; dir++) {
            int nx = x + Controls.DX[dir], ny = y + Controls.DY[dir];
            if (g.walkable(nx, ny) && d.start[nx][ny] >= best) {
                best = d.start[nx][ny];
                bestDir = dir;
            }
        }
        return bestDir;
    }

    /** Đi tới mục tiêu đáng giá nhất: đồ, đồng đội bị nhốt, đối thủ bị nhốt, đối thủ, hộp. */
    static int seek(Game g, Player p, Danger d, boolean hurry) {
        int sx = p.cx, sy = p.cy;
        Search q = g.scratch.seek;
        q.begin(sx, sy);

        float best = NO_SCORE;
        int bestDir = Controls.NONE;
        boolean canBomb = p.active < p.maxBombs;

        while (q.head < q.tail) {
            int x = q.qx[q.head], y = q.qy[q.head];
            q.head++;
            int k = q.dist[x][y];

            float score = NO_SCORE;
            if (g.item[x][y] != Game.IT_NONE) score = itemScore(p, g.item[x][y]);
            for (int i = 0; i < g.players.size(); i++) {
                Player o = g.players.get(i);
                if (o == p || o.state != Player.TRAPPED) continue;
                if (o.cx == x && o.cy == y) score = Math.max(score, o.team == p.team ? 16f : 13f);
            }
            float bombing = NO_SCORE;
            if (canBomb && foeInLine(g, p, x, y)) bombing = hurry ? 14f : 7f;
            if (canBomb && nextToBox(g, x, y)) bombing = Math.max(bombing, 5f);

            if (score > NO_SCORE || bombing > NO_SCORE) {
                float jitter = g.rnd.nextFloat() * 1.5f;
                // Chỉ nhắm chỗ đặt bom nếu đặt xong còn chạy được, không thì bot đứng chôn chân ở đó.
                // Kiểm tra này tốn công nên chỉ làm khi điểm đủ để thắng mục tiêu đang chọn.
                if (bombing > score && bombing - k + jitter > best && canBombAt(g, p, x, y)) score = bombing;
                if (score > NO_SCORE && score - k + jitter > best) {
                    best = score - k + jitter;
                    bestDir = q.first[x][y];
                }
            }

            for (int dir = 0; dir < 4; dir++) {
                int nx = x + Controls.DX[dir], ny = y + Controls.DY[dir];
                if (!g.walkable(nx, ny) || q.dist[nx][ny] >= 0 || !d.safeSpot(nx, ny, 0f)) continue;
                q.dist[nx][ny] = k + 1;
                q.first[nx][ny] = k == 0 ? dir : q.first[x][y];
                q.push(nx, ny);
            }
        }
        if (best > NO_SCORE) return bestDir;

        // Không có mục tiêu: đi lang thang
        int start = g.rnd.nextInt(4);
        for (int i = 0; i < 4; i++) {
            int dir = (start + i) % 4;
            int nx = sx + Controls.DX[dir], ny = sy + Controls.DY[dir];
            if (g.walkable(nx, ny) && d.safeSpot(nx, ny, 0f)) return dir;
        }
        return Controls.NONE;
    }

    /** Độ hấp dẫn của món đồ; khiên và giày đã có rồi thì ít ham hơn. */
    private static float itemScore(Player p, int it) {
        switch (it) {
            case Game.IT_MEGA: return 15f;
            case Game.IT_SHIELD: return p.shield ? 3f : 13f;
            case Game.IT_KICK: return p.canKick ? 3f : 11f;
            default: return 12f;
        }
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
        for (int j = 0; j < g.players.size(); j++) {
            Player o = g.players.get(j);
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
