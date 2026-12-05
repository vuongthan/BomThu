package vn.family.bomthu;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/** Toàn bộ luật chơi và các màn hình (menu, chờ người 2, đang chơi, tạm dừng, kết thúc ván). */
final class Game {
    static final int COLS = 15, ROWS = 13;
    static final int EMPTY = 0, WALL = 1, BOX = 2;
    static final int IT_NONE = 0, IT_BOMB = 1, IT_FIRE = 2, IT_SPEED = 3;
    /** Khiên bảo vệ, giày đá bom, túi kho báu (thêm bom và thêm tầm nổ). */
    static final int IT_SHIELD = 4, IT_KICK = 5, IT_MEGA = 6;

    static final int S_MENU = 0, S_JOIN = 1, S_PLAY = 2, S_PAUSE = 3, S_END = 4;
    static final int M_VS = 0, M_COOP = 1, M_SOLO = 2;

    static final String[] MENU = {
            "Hai người đấu nhau",
            "Hai người hợp sức đánh máy",
            "Một người đấu với máy",
            "Độ khó của máy",
            "Thoát"
    };
    static final String[] LEVEL = {"Dễ", "Vừa"};
    static final int MENU_LEVEL = 3, MENU_QUIT = 4;
    static final String[] PAUSE = {"Chơi tiếp", "Chơi lại ván này", "Về menu"};

    static final float BOMB_TIME = 2.6f, FLAME_TIME = 0.55f, BURN_TIME = 0.35f;
    static final float TRAP_TIME = 5f, ROUND_TIME = 180f, READY_TIME = 2f;
    /** 40 giây cuối: bom rơi từ trên trời xuống. */
    static final float RAIN_TIME = 40f;
    /** Tốc độ bom bị đá (ô mỗi giây). */
    static final float SLIDE_SPEED = 9.5f;
    /** Đồ vừa hiện ra từ hộp được lửa "tha" trong chốc lát. */
    static final float ITEM_GRACE = 0.25f;
    static final float SHIELD_INVULN = 1.6f, SHIELD_POP_TIME = 0.5f;
    /** Tỉ lệ hộp có đồ. */
    static final float DROP_CHANCE = 0.46f;

    static final class Bomb {
        int x, y;
        final int range;
        final Player owner;
        float t = BOMB_TIME;
        /** Hiệu ứng rơi từ trên trời (giây còn lại). */
        float fall;
        boolean exploded;
        /** Hướng đang trượt sau khi bị đá, hoặc NONE. */
        int slideDir = Controls.NONE;
        /** Phần đường đã trượt từ ô (x, y) sang ô kế tiếp, 0..1. */
        float slideProg;

        Bomb(int x, int y, Player owner) {
            this.x = x;
            this.y = y;
            this.owner = owner;
            this.range = owner.range;
        }

        /** Vị trí nội suy để vẽ cho mượt. */
        float sx() { return slideDir == Controls.NONE ? x : x + Controls.DX[slideDir] * slideProg; }

        float sy() { return slideDir == Controls.NONE ? y : y + Controls.DY[slideDir] * slideProg; }
    }

    final int[][] cell = new int[COLS][ROWS];
    final int[][] hidden = new int[COLS][ROWS];
    final int[][] item = new int[COLS][ROWS];
    final float[][] itemGrace = new float[COLS][ROWS];
    final float[][] flame = new float[COLS][ROWS];
    /** Hình dạng tia lửa: 1 ngang, 2 dọc, 4 tâm. */
    final int[][] flameShape = new int[COLS][ROWS];
    final float[][] burn = new float[COLS][ROWS];
    final int[][] boxColor = new int[COLS][ROWS];

    final ArrayList<Bomb> bombs = new ArrayList<>();
    final ArrayList<Player> players = new ArrayList<>();
    final Random rnd = new Random();
    /** Chủ của bom "mưa bom" (không thuộc đội nào). */
    final Player sky = new Player(Player.CAT, -1, -2, 0, 0);
    float rainT;

    // Vùng nhớ dùng lại mỗi khung hình để không tạo rác
    final Bot.Scratch scratch = new Bot.Scratch();
    private final ArrayList<Bomb> bombsTmp = new ArrayList<>();
    private final boolean[] seen = new boolean[4];
    private int lastTeam = -1;

    final Controls in;
    final Sounds sfx;
    final Runnable onQuit;

    int state = S_MENU, mode = M_VS, difficulty = 0;
    int menuSel = 0, pauseSel = 0;
    final int[] slotDev = {-1, -1};
    final int[] wins = new int[4];
    String[] teamName = new String[4];
    int teamCount;

    float time, roundLeft, ready, endT, shake;
    int winner = -1;
    boolean ending;
    float endDelay;

    Game(Controls in, Sounds sfx, Runnable onQuit) {
        this.in = in;
        this.sfx = sfx;
        this.onQuit = onQuit;
        buildBoard(); // nền cho màn hình menu
    }

    // ================= Vòng cập nhật =================

    void update(float dt) {
        time += dt;
        if (shake > 0) shake -= dt;
        List<int[]> ev = in.drain();
        switch (state) {
            case S_MENU: menu(ev); break;
            case S_JOIN: join(ev); break;
            case S_PLAY: play(ev, dt); break;
            case S_PAUSE: pause(ev); break;
            case S_END: end(ev, dt); break;
        }
    }

    void onAppPaused() {
        if (state == S_PLAY) {
            state = S_PAUSE;
            pauseSel = 0;
        }
    }

    private void menu(List<int[]> ev) {
        for (int[] e : ev) {
            if (e[1] == Controls.UP) { menuSel = (menuSel + MENU.length - 1) % MENU.length; sfx.play(Sounds.TICK); }
            else if (e[1] == Controls.DOWN) { menuSel = (menuSel + 1) % MENU.length; sfx.play(Sounds.TICK); }
            else if (e[1] == Controls.EV_BACK) { onQuit.run(); return; }
            else if (menuSel == MENU_LEVEL && (e[1] == Controls.LEFT || e[1] == Controls.RIGHT
                    || e[1] == Controls.EV_ACTION || e[1] == Controls.EV_START)) {
                difficulty = 1 - difficulty;
                sfx.play(Sounds.TICK);
            }
            else if (e[1] == Controls.EV_ACTION || e[1] == Controls.EV_START) {
                if (menuSel == MENU_QUIT) { onQuit.run(); return; }
                mode = menuSel;
                slotDev[0] = e[0];
                slotDev[1] = -1;
                Arrays.fill(wins, 0);
                sfx.play(Sounds.PICK);
                if (mode == M_SOLO) newRound();
                else state = S_JOIN;
                return;
            }
        }
    }

    private void join(List<int[]> ev) {
        for (int[] e : ev) {
            if (e[1] == Controls.EV_BACK) { state = S_MENU; return; }
            if ((e[1] == Controls.EV_ACTION || e[1] == Controls.EV_START) && e[0] != slotDev[0]) {
                slotDev[1] = e[0];
                sfx.play(Sounds.PICK);
                newRound();
                return;
            }
        }
    }

    private void pause(List<int[]> ev) {
        for (int[] e : ev) {
            rebind(e);
            if (e[1] == Controls.UP) { pauseSel = (pauseSel + PAUSE.length - 1) % PAUSE.length; sfx.play(Sounds.TICK); }
            else if (e[1] == Controls.DOWN) { pauseSel = (pauseSel + 1) % PAUSE.length; sfx.play(Sounds.TICK); }
            else if (e[1] == Controls.EV_BACK || e[1] == Controls.EV_START) { state = S_PLAY; return; }
            else if (e[1] == Controls.EV_ACTION) {
                if (pauseSel == 0) state = S_PLAY;
                else if (pauseSel == 1) newRound();
                else state = S_MENU;
                return;
            }
        }
    }

    private void end(List<int[]> ev, float dt) {
        endT += dt;
        if (endT < 1f) return;
        for (int[] e : ev) {
            if (e[1] == Controls.EV_ACTION || e[1] == Controls.EV_START) { newRound(); return; }
            if (e[1] == Controls.EV_BACK) { state = S_MENU; return; }
        }
    }

    /**
     * Tay cầm của một người chơi bị mất kết nối (bật lại thường nhận mã mới): tay cầm chưa thuộc ai
     * bấm nút sẽ nhận lại chỗ đó. Nút Back không tính, để remote bấm tạm dừng không chiếm chỗ.
     */
    private void rebind(int[] e) {
        int id = e[0];
        if (id < 0 || e[1] == Controls.EV_BACK || id == slotDev[0] || id == slotDev[1]) return;
        for (int s = 0; s < slotDev.length; s++) {
            if (slotDev[s] >= 0 && !in.hasDevice(slotDev[s])) {
                slotDev[s] = id;
                return;
            }
        }
    }

    // ================= Ván chơi =================

    void newRound() {
        buildBoard();
        bombs.clear();
        players.clear();
        switch (mode) {
            case M_VS:
                players.add(new Player(Player.CAT, 0, 0, 1, 1));
                players.add(new Player(Player.BEAR, 1, 1, COLS - 2, ROWS - 2));
                teamCount = 2;
                teamName[0] = "Người 1 (Mèo)";
                teamName[1] = "Người 2 (Gấu)";
                break;
            case M_COOP:
                players.add(new Player(Player.CAT, 0, 0, 1, 1));
                players.add(new Player(Player.BEAR, 0, 1, 1, ROWS - 2));
                players.add(new Player(Player.RABBIT, 1, -1, COLS - 2, 1));
                players.add(new Player(Player.FROG, 1, -1, COLS - 2, ROWS - 2));
                teamCount = 2;
                teamName[0] = "Đội Mèo – Gấu";
                teamName[1] = "Đội máy";
                break;
            default:
                players.add(new Player(Player.CAT, 0, 0, 1, 1));
                players.add(new Player(Player.RABBIT, 1, -1, COLS - 2, ROWS - 2));
                players.add(new Player(Player.FROG, 2, -1, COLS - 2, 1));
                teamCount = 3;
                teamName[0] = "Người 1 (Mèo)";
                teamName[1] = "Thỏ (máy)";
                teamName[2] = "Ếch (máy)";
        }
        roundLeft = ROUND_TIME;
        ready = READY_TIME;
        rainT = 0;
        sky.active = 0;
        sky.maxBombs = 99;
        sky.range = 2;
        ending = false;
        endDelay = 0;
        winner = -1;
        endT = 0;
        state = S_PLAY;
    }

    void buildBoard() {
        for (int x = 0; x < COLS; x++) {
            for (int y = 0; y < ROWS; y++) {
                item[x][y] = IT_NONE;
                itemGrace[x][y] = 0;
                hidden[x][y] = IT_NONE;
                flame[x][y] = 0;
                flameShape[x][y] = 0;
                burn[x][y] = 0;
                boxColor[x][y] = rnd.nextInt(4);
                if (x == 0 || y == 0 || x == COLS - 1 || y == ROWS - 1 || (x % 2 == 0 && y % 2 == 0)) {
                    cell[x][y] = WALL;
                } else if (!spawnZone(x, y) && rnd.nextFloat() < 0.72f) {
                    cell[x][y] = BOX;
                    if (rnd.nextFloat() < DROP_CHANCE) hidden[x][y] = rollItem(rnd.nextFloat());
                } else {
                    cell[x][y] = EMPTY;
                }
            }
        }
    }

    /** Chọn loại đồ theo r trong [0, 1): bom 28%, lửa 24%, tốc độ 20%, khiên 11%, giày 11%, túi 6%. */
    static int rollItem(float r) {
        if (r < 0.28f) return IT_BOMB;
        if (r < 0.52f) return IT_FIRE;
        if (r < 0.72f) return IT_SPEED;
        if (r < 0.83f) return IT_SHIELD;
        if (r < 0.94f) return IT_KICK;
        return IT_MEGA;
    }

    private static boolean spawnZone(int x, int y) {
        int dx = Math.min(x - 1, COLS - 2 - x), dy = Math.min(y - 1, ROWS - 2 - y);
        return dx + dy <= 1;
    }

    private void play(List<int[]> ev, float dt) {
        for (int[] e : ev) {
            rebind(e);
            if (e[1] == Controls.EV_START || e[1] == Controls.EV_BACK) {
                state = S_PAUSE;
                pauseSel = 0;
                return;
            }
            if (e[1] == Controls.EV_ACTION && ready <= 0) {
                for (int i = 0; i < players.size(); i++) {
                    Player p = players.get(i);
                    if (!p.isBot() && slotDev[p.slot] == e[0]) placeBomb(p);
                }
            }
        }

        if (ready > 0) {
            ready -= dt;
            return;
        }

        for (int i = 0; i < players.size(); i++) {
            Player p = players.get(i);
            if (p.isBot()) {
                Bot.think(this, p, dt);
            } else {
                int dev = slotDev[p.slot];
                p.want = p.state == Player.ALIVE ? in.heldDir(dev) : Controls.NONE;
                p.alt = p.want != Controls.NONE ? in.heldDirFallback(dev, p.want) : Controls.NONE;
            }
        }
        for (int i = 0; i < players.size(); i++) players.get(i).update(this, dt);

        updateBombs(dt);

        // Lửa, hộp đang cháy, đồ mới hiện
        for (int x = 0; x < COLS; x++) {
            for (int y = 0; y < ROWS; y++) {
                if (flame[x][y] > 0) {
                    flame[x][y] -= dt;
                    if (flame[x][y] <= 0) { flame[x][y] = 0; flameShape[x][y] = 0; }
                }
                if (itemGrace[x][y] > 0) itemGrace[x][y] -= dt;
                if (burn[x][y] > 0) {
                    burn[x][y] -= dt;
                    if (burn[x][y] <= 0) {
                        burn[x][y] = 0;
                        cell[x][y] = EMPTY;
                        item[x][y] = hidden[x][y];
                        hidden[x][y] = IT_NONE;
                        if (item[x][y] != IT_NONE) itemGrace[x][y] = ITEM_GRACE;
                    }
                }
            }
        }

        interact();

        if (!ending && roundLeft < RAIN_TIME) rain(dt);

        if (!ending) {
            roundLeft -= dt;
            if (roundLeft <= 0) { roundLeft = 0; finish(); }
            else if (teamsInPlay() <= 1) finish();
        } else {
            endDelay -= dt;
            if (endDelay <= 0) {
                // Chỉ chốt thắng thua lúc này: bom vẫn có thể hạ nốt đội còn lại trong lúc chờ
                winner = findWinner();
                state = S_END;
                endT = 0;
                if (winner >= 0) wins[winner]++;
                sfx.play(Sounds.WIN);
            }
        }
    }

    private void updateBombs(float dt) {
        // Duyệt trên bản sao vì nổ dây chuyền xóa bớt bom
        bombsTmp.clear();
        for (int i = 0; i < bombs.size(); i++) bombsTmp.add(bombs.get(i));
        for (int i = 0; i < bombsTmp.size(); i++) {
            Bomb b = bombsTmp.get(i);
            if (b.exploded) continue;
            if (b.fall > 0) b.fall -= dt;
            b.t -= dt;
            if (b.t <= 0) explode(b);
            else if (b.slideDir != Controls.NONE) slide(b, dt);
        }
        bombsTmp.clear();
    }

    /** Mưa bom: càng gần hết giờ bom rơi càng dày. */
    private void rain(float dt) {
        rainT -= dt;
        if (rainT > 0) return;
        rainT = 0.6f + 1.4f * (roundLeft / RAIN_TIME);
        for (int tries = 0; tries < 30; tries++) {
            int x = 1 + rnd.nextInt(COLS - 2), y = 1 + rnd.nextInt(ROWS - 2);
            if (cell[x][y] != EMPTY || hasBomb(x, y) || flame[x][y] > 0) continue;
            if (playerAt(x, y) || playerLeaving(x, y)) continue;
            Bomb b = new Bomb(x, y, sky);
            b.fall = 0.5f;
            bombs.add(b);
            sky.active++;
            sfx.play(Sounds.PLACE);
            return;
        }
    }

    /** Có người còn trên sân đang ở ô (x, y) hoặc đang bước vào ô đó. */
    boolean playerAt(int x, int y) {
        for (int i = 0; i < players.size(); i++) {
            Player p = players.get(i);
            if (!p.inPlay()) continue;
            if (p.tileX() == x && p.tileY() == y) return true;
            if (p.moving && p.nx == x && p.ny == y) return true;
        }
        return false;
    }

    /** Có người còn trên sân vẫn tính ô (x, y) là ô xuất phát. */
    private boolean playerLeaving(int x, int y) {
        for (int i = 0; i < players.size(); i++) {
            Player p = players.get(i);
            if (p.inPlay() && p.cx == x && p.cy == y) return true;
        }
        return false;
    }

    private void interact() {
        for (int i = 0; i < players.size(); i++) {
            Player p = players.get(i);
            if (p.state == Player.ALIVE) {
                int x = p.tileX(), y = p.tileY();
                if (flame[x][y] > 0 && p.invuln <= 0) {
                    if (p.shield) {
                        p.shield = false;
                        p.invuln = SHIELD_INVULN;
                        p.shieldPop = SHIELD_POP_TIME;
                        sfx.play(Sounds.SAVE);
                    } else {
                        p.state = Player.TRAPPED;
                        p.trap = TRAP_TIME;
                        p.stop();
                        p.cx = x;
                        p.cy = y;
                        p.nx = x;
                        p.ny = y;
                        sfx.play(Sounds.TRAP);
                        continue;
                    }
                }
                int it = item[x][y];
                if (it != IT_NONE) {
                    item[x][y] = IT_NONE;
                    itemGrace[x][y] = 0;
                    give(p, it);
                    sfx.play(Sounds.PICK);
                }
            } else if (p.state == Player.TRAPPED && p.trap <= 0) {
                p.state = Player.DEAD;
                sfx.play(Sounds.POP);
            }
        }
        // Chạm vào người bị nhốt: đồng đội thì cứu, đối thủ thì làm vỡ bong bóng
        for (int i = 0; i < players.size(); i++) {
            Player a = players.get(i);
            if (a.state != Player.ALIVE) continue;
            for (int j = 0; j < players.size(); j++) {
                Player b = players.get(j);
                if (b == a || b.state != Player.TRAPPED) continue;
                float dx = a.px() - b.px(), dy = a.py() - b.py();
                if (dx * dx + dy * dy > 0.36f) continue;
                if (a.team == b.team) {
                    b.state = Player.ALIVE;
                    b.invuln = 1.5f;
                    sfx.play(Sounds.SAVE);
                } else {
                    b.state = Player.DEAD;
                    sfx.play(Sounds.POP);
                }
            }
        }
    }

    /** Cộng tác dụng của món đồ vừa nhặt. */
    void give(Player p, int it) {
        switch (it) {
            case IT_BOMB:
                addBomb(p);
                break;
            case IT_FIRE:
                addRange(p);
                break;
            case IT_SPEED:
                p.speed = Math.min(Player.MAX_SPEED, p.speed + Player.SPEED_STEP);
                break;
            case IT_SHIELD:
                p.shield = true;
                break;
            case IT_KICK:
                p.canKick = true;
                break;
            case IT_MEGA:
                addBomb(p);
                addRange(p);
                break;
        }
    }

    private static void addBomb(Player p) { p.maxBombs = Math.min(Player.MAX_BOMBS, p.maxBombs + 1); }

    private static void addRange(Player p) { p.range = Math.min(Player.MAX_RANGE, p.range + 1); }

    /** Số đội còn người trên sân; đội gặp cuối cùng được ghi vào lastTeam. */
    private int teamsInPlay() {
        Arrays.fill(seen, false);
        int alive = 0;
        lastTeam = -1;
        for (int i = 0; i < players.size(); i++) {
            Player p = players.get(i);
            if (p.inPlay() && !seen[p.team]) {
                seen[p.team] = true;
                alive++;
                lastTeam = p.team;
            }
        }
        return alive;
    }

    /** Đội duy nhất còn trên sân; -1 (hòa) nếu không còn ai hoặc còn nhiều đội. */
    int findWinner() { return teamsInPlay() == 1 ? lastTeam : -1; }

    private void finish() {
        ending = true;
        endDelay = 1.2f;
    }

    // ================= Bom và lửa =================

    boolean inside(int x, int y) { return x >= 0 && y >= 0 && x < COLS && y < ROWS; }

    Bomb bombAt(int x, int y) {
        for (int i = 0; i < bombs.size(); i++) {
            Bomb b = bombs.get(i);
            if (b.x == x && b.y == y && !b.exploded) return b;
        }
        return null;
    }

    boolean hasBomb(int x, int y) { return bombAt(x, y) != null; }

    boolean walkable(int x, int y) {
        return inside(x, y) && cell[x][y] == EMPTY && !hasBomb(x, y);
    }

    void placeBomb(Player p) {
        if (p.state != Player.ALIVE || p.active >= p.maxBombs) return;
        int x = p.tileX(), y = p.tileY();
        if (hasBomb(x, y) || cell[x][y] != EMPTY) return;
        bombs.add(new Bomb(x, y, p));
        p.active++;
        sfx.play(Sounds.PLACE);
    }

    /** Bom có trượt vào ô (x, y) được không. */
    boolean canSlideInto(int x, int y) {
        return walkable(x, y) && !playerAt(x, y);
    }

    /** Người có giày đá bom đẩy vào quả bom nằm yên ở ô kề theo hướng d. */
    boolean tryKick(Player p, int d) {
        if (!p.canKick || p.state != Player.ALIVE) return false;
        int x = p.cx + Controls.DX[d], y = p.cy + Controls.DY[d];
        Bomb b = bombAt(x, y);
        if (b == null || b.slideDir != Controls.NONE || b.fall > 0) return false;
        if (!canSlideInto(x + Controls.DX[d], y + Controls.DY[d])) return false;
        b.slideDir = d;
        b.slideProg = 0f;
        sfx.play(Sounds.PLACE);
        return true;
    }

    private void slide(Bomb b, float dt) {
        float left = SLIDE_SPEED * dt;
        while (b.slideDir != Controls.NONE) {
            int x = b.x + Controls.DX[b.slideDir], y = b.y + Controls.DY[b.slideDir];
            if (!canSlideInto(x, y)) {
                stopSlide(b);
                return;
            }
            if (left <= 0) return;
            float need = 1f - b.slideProg;
            if (left < need) {
                b.slideProg += left;
                return;
            }
            left -= need;
            b.x = x;
            b.y = y;
            b.slideProg = 0f;
            if (flame[x][y] > 0) {
                explode(b);
                return;
            }
        }
    }

    private static void stopSlide(Bomb b) {
        b.slideDir = Controls.NONE;
        b.slideProg = 0f;
    }

    void explode(Bomb b) {
        if (b.exploded) return;
        if (b.slideDir != Controls.NONE) {
            // Đang trượt quá nửa đường thì nổ ở ô kế, đúng với chỗ nhìn thấy
            int x = b.x + Controls.DX[b.slideDir], y = b.y + Controls.DY[b.slideDir];
            if (b.slideProg >= 0.5f && canSlideInto(x, y)) {
                b.x = x;
                b.y = y;
            }
            stopSlide(b);
        }
        b.exploded = true;
        bombs.remove(b);
        b.owner.active = Math.max(0, b.owner.active - 1);
        setFlame(b.x, b.y, 4);
        burnItem(b.x, b.y);
        for (int d = 0; d < 4; d++) {
            int shape = (d == Controls.LEFT || d == Controls.RIGHT) ? 1 : 2;
            for (int i = 1; i <= b.range; i++) {
                int x = b.x + Controls.DX[d] * i, y = b.y + Controls.DY[d] * i;
                if (!inside(x, y) || cell[x][y] == WALL) break;
                if (cell[x][y] == BOX) {
                    if (burn[x][y] <= 0) burn[x][y] = BURN_TIME;
                    break;
                }
                setFlame(x, y, shape);
                burnItem(x, y);
                Bomb o = bombAt(x, y);
                if (o != null) {
                    explode(o);
                    break;
                }
            }
        }
        shake = 0.18f;
        sfx.play(Sounds.BOOM);
    }

    private void burnItem(int x, int y) {
        if (itemGrace[x][y] <= 0) item[x][y] = IT_NONE;
    }

    private void setFlame(int x, int y, int shape) {
        flame[x][y] = FLAME_TIME;
        flameShape[x][y] |= shape;
    }

    // ================= Dùng khi vẽ =================

    Player human(int slot) {
        for (Player p : players) if (p.slot == slot) return p;
        return null;
    }
}
