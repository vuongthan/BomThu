package vn.family.bomthu;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Toàn bộ luật chơi và các màn hình (menu, chờ người 2, đang chơi, tạm dừng, kết thúc ván). */
final class Game {
    static final int COLS = 15, ROWS = 13;
    static final int EMPTY = 0, WALL = 1, BOX = 2;
    static final int IT_NONE = 0, IT_BOMB = 1, IT_FIRE = 2, IT_SPEED = 3;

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

    static final class Bomb {
        final int x, y, range;
        final Player owner;
        float t = BOMB_TIME;
        /** Hiệu ứng rơi từ trên trời (giây còn lại). */
        float fall;
        boolean exploded;

        Bomb(int x, int y, Player owner) {
            this.x = x;
            this.y = y;
            this.owner = owner;
            this.range = owner.range;
        }
    }

    final int[][] cell = new int[COLS][ROWS];
    final int[][] hidden = new int[COLS][ROWS];
    final int[][] item = new int[COLS][ROWS];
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
                java.util.Arrays.fill(wins, 0);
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
                hidden[x][y] = IT_NONE;
                flame[x][y] = 0;
                flameShape[x][y] = 0;
                burn[x][y] = 0;
                boxColor[x][y] = rnd.nextInt(4);
                if (x == 0 || y == 0 || x == COLS - 1 || y == ROWS - 1 || (x % 2 == 0 && y % 2 == 0)) {
                    cell[x][y] = WALL;
                } else if (!spawnZone(x, y) && rnd.nextFloat() < 0.72f) {
                    cell[x][y] = BOX;
                    if (rnd.nextFloat() < 0.42f) {
                        float r = rnd.nextFloat();
                        hidden[x][y] = r < 0.4f ? IT_BOMB : r < 0.75f ? IT_FIRE : IT_SPEED;
                    }
                } else {
                    cell[x][y] = EMPTY;
                }
            }
        }
    }

    private static boolean spawnZone(int x, int y) {
        int dx = Math.min(x - 1, COLS - 2 - x), dy = Math.min(y - 1, ROWS - 2 - y);
        return dx + dy <= 1;
    }

    private void play(List<int[]> ev, float dt) {
        for (int[] e : ev) {
            if (e[1] == Controls.EV_START || e[1] == Controls.EV_BACK) {
                state = S_PAUSE;
                pauseSel = 0;
                return;
            }
            if (e[1] == Controls.EV_ACTION && ready <= 0) {
                for (Player p : players) if (!p.isBot() && slotDev[p.slot] == e[0]) placeBomb(p);
            }
        }

        if (ready > 0) {
            ready -= dt;
            return;
        }

        for (Player p : players) {
            if (p.isBot()) Bot.think(this, p, dt);
            else p.want = p.state == Player.ALIVE ? in.heldDir(slotDev[p.slot]) : Controls.NONE;
        }
        for (Player p : players) p.update(this, dt);

        // Bom
        for (Bomb b : new ArrayList<>(bombs)) {
            if (b.exploded) continue;
            if (b.fall > 0) b.fall -= dt;
            b.t -= dt;
            if (b.t <= 0) explode(b);
        }

        // Lửa và hộp đang cháy
        for (int x = 0; x < COLS; x++) {
            for (int y = 0; y < ROWS; y++) {
                if (flame[x][y] > 0) {
                    flame[x][y] -= dt;
                    if (flame[x][y] <= 0) { flame[x][y] = 0; flameShape[x][y] = 0; }
                }
                if (burn[x][y] > 0) {
                    burn[x][y] -= dt;
                    if (burn[x][y] <= 0) {
                        burn[x][y] = 0;
                        cell[x][y] = EMPTY;
                        item[x][y] = hidden[x][y];
                        hidden[x][y] = IT_NONE;
                    }
                }
            }
        }

        interact();

        if (!ending && roundLeft < RAIN_TIME) rain(dt);

        if (!ending) {
            roundLeft -= dt;
            if (roundLeft <= 0) { roundLeft = 0; finish(-1); }
            else checkEnd();
        } else {
            endDelay -= dt;
            if (endDelay <= 0) {
                state = S_END;
                endT = 0;
                if (winner >= 0) wins[winner]++;
                sfx.play(Sounds.WIN);
            }
        }
    }

    /** Mưa bom: càng gần hết giờ bom rơi càng dày. */
    private void rain(float dt) {
        rainT -= dt;
        if (rainT > 0) return;
        rainT = 0.6f + 1.4f * (roundLeft / RAIN_TIME);
        for (int tries = 0; tries < 30; tries++) {
            int x = 1 + rnd.nextInt(COLS - 2), y = 1 + rnd.nextInt(ROWS - 2);
            if (cell[x][y] != EMPTY || hasBomb(x, y) || flame[x][y] > 0) continue;
            boolean onPlayer = false;
            for (Player p : players) {
                if (p.inPlay() && Math.abs(p.tileX() - x) + Math.abs(p.tileY() - y) == 0) { onPlayer = true; break; }
            }
            if (onPlayer) continue;
            Bomb b = new Bomb(x, y, sky);
            b.fall = 0.5f;
            bombs.add(b);
            sky.active++;
            sfx.play(Sounds.PLACE);
            return;
        }
    }

    private void interact() {
        for (Player p : players) {
            if (p.state == Player.ALIVE) {
                int x = p.tileX(), y = p.tileY();
                if (flame[x][y] > 0 && p.invuln <= 0) {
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
                int it = item[x][y];
                if (it != IT_NONE) {
                    item[x][y] = IT_NONE;
                    if (it == IT_BOMB) p.maxBombs = Math.min(Player.MAX_BOMBS, p.maxBombs + 1);
                    else if (it == IT_FIRE) p.range = Math.min(Player.MAX_RANGE, p.range + 1);
                    else p.speed = Math.min(Player.MAX_SPEED, p.speed + Player.SPEED_STEP);
                    sfx.play(Sounds.PICK);
                }
            } else if (p.state == Player.TRAPPED && p.trap <= 0) {
                p.state = Player.DEAD;
                sfx.play(Sounds.POP);
            }
        }
        // Chạm vào người bị nhốt: đồng đội thì cứu, đối thủ thì làm vỡ bong bóng
        for (Player a : players) {
            if (a.state != Player.ALIVE) continue;
            for (Player b : players) {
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

    private void checkEnd() {
        int alive = 0, last = -1;
        boolean[] seen = new boolean[4];
        for (Player p : players) {
            if (p.inPlay() && !seen[p.team]) {
                seen[p.team] = true;
                alive++;
                last = p.team;
            }
        }
        if (alive <= 1) finish(alive == 1 ? last : -1);
    }

    private void finish(int team) {
        ending = true;
        winner = team;
        endDelay = 1.2f;
    }

    // ================= Bom và lửa =================

    boolean inside(int x, int y) { return x >= 0 && y >= 0 && x < COLS && y < ROWS; }

    Bomb bombAt(int x, int y) {
        for (Bomb b : bombs) if (b.x == x && b.y == y && !b.exploded) return b;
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

    void explode(Bomb b) {
        if (b.exploded) return;
        b.exploded = true;
        bombs.remove(b);
        b.owner.active = Math.max(0, b.owner.active - 1);
        setFlame(b.x, b.y, 4);
        item[b.x][b.y] = IT_NONE;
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
                item[x][y] = IT_NONE;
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
