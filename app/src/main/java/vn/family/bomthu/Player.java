package vn.family.bomthu;

/** Một nhân vật trên sân: người chơi hoặc máy. Di chuyển theo từng ô, có nội suy cho mượt. */
final class Player {
    static final int ALIVE = 0, TRAPPED = 1, DEAD = 2;

    static final int CAT = 0, BEAR = 1, RABBIT = 2, FROG = 3;
    static final String[] ANIMAL_NAME = {"Mèo", "Gấu", "Thỏ", "Ếch"};

    static final float BASE_SPEED = 3.2f, SPEED_STEP = 0.55f, MAX_SPEED = 5.4f;
    static final int MAX_BOMBS = 6, MAX_RANGE = 7;

    final int animal, team;
    /** Vị trí người chơi (0, 1) hoặc -1 nếu là máy. */
    final int slot;

    // Ô đang đứng (c) và ô đang đi tới (n) khi moving
    int cx, cy, nx, ny;
    boolean moving;
    float prog;
    int moveDir = Controls.NONE;
    int want = Controls.NONE;
    int facing = Controls.DOWN;

    float speed = BASE_SPEED;
    int maxBombs = 1, range = 2, active = 0;

    int state = ALIVE;
    float trap, invuln, walk, goneT;

    // Dành cho máy
    float bombCd, idle, react;

    Player(int animal, int team, int slot, int x, int y) {
        this.animal = animal;
        this.team = team;
        this.slot = slot;
        cx = nx = x;
        cy = ny = y;
    }

    boolean isBot() { return slot < 0; }

    boolean inPlay() { return state != DEAD; }

    int tileX() { return moving && prog >= 0.5f ? nx : cx; }

    int tileY() { return moving && prog >= 0.5f ? ny : cy; }

    float px() { return moving ? cx + (nx - cx) * prog : cx; }

    float py() { return moving ? cy + (ny - cy) * prog : cy; }

    String label() {
        return isBot() ? ANIMAL_NAME[animal] + " (máy)" : "Người " + (slot + 1) + " – " + ANIMAL_NAME[animal];
    }

    void update(Game g, float dt) {
        if (invuln > 0) invuln -= dt;
        if (state == TRAPPED) {
            trap -= dt;
            walk += dt * 4f;
            return;
        }
        if (state == DEAD) {
            goneT += dt;
            return;
        }
        if (want != Controls.NONE) facing = want;

        if (moving) {
            // Quay đầu giữa chừng
            if (want != Controls.NONE && want == (moveDir + 2) % 4) {
                boolean onFrom = prog < 0.5f;
                if (onFrom || !g.hasBomb(cx, cy)) {
                    int sx = cx, sy = cy;
                    cx = nx;
                    cy = ny;
                    nx = sx;
                    ny = sy;
                    prog = 1f - prog;
                    moveDir = want;
                }
            }
            prog += speed * dt;
            walk += speed * dt * (float) Math.PI;
            if (prog >= 1f) {
                float left = prog - 1f;
                cx = nx;
                cy = ny;
                moving = false;
                prog = 0f;
                if (want != Controls.NONE && tryStart(g, want)) prog = Math.min(left, 0.9f);
            }
        } else if (want != Controls.NONE) {
            tryStart(g, want);
        }
    }

    private boolean tryStart(Game g, int d) {
        int x = cx + Controls.DX[d], y = cy + Controls.DY[d];
        if (!g.walkable(x, y)) return false;
        nx = x;
        ny = y;
        moveDir = d;
        facing = d;
        moving = true;
        prog = 0f;
        return true;
    }

    void stop() {
        moving = false;
        prog = 0f;
        nx = cx;
        ny = cy;
    }
}
