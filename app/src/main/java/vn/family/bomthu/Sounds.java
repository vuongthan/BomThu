package vn.family.bomthu;

/** Âm thanh của game. */
interface Sounds {
    int PLACE = 0, BOOM = 1, PICK = 2, TRAP = 3, POP = 4, WIN = 5, TICK = 6, SAVE = 7;

    void play(int which);
}
