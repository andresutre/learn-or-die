package dev.everyday.mandarin;

record TeacherPose(int phase, Eyes eyes, int mouth) {
    enum Eyes { OPEN, HALF, CLOSED, WINK }

    static final int WIDTH = 128;
    static final int HEIGHT = 160;
    static final int SPLIT = 79;
    static final int PHASES = 32;
    private static final int POSES_PER_ROW = 4;
    private static final int EXPRESSIONS = 4;
    static final int SHEET_WIDTH = WIDTH * POSES_PER_ROW * EXPRESSIONS;
    static final int SHEET_HEIGHT = HEIGHT * PHASES / POSES_PER_ROW;

    static TeacherPose at(int ticks, WorldTurn turn, int mouth) {
        if (turn.stage() == WorldTurn.Stage.CORRECT && turn.age() < 24) {
            Eyes eyes = turn.age() >= 5 && turn.age() < 12 ? Eyes.WINK : Eyes.OPEN;
            return new TeacherPose(ticks / 2 % PHASES, eyes, mouth);
        }
        return speaking(ticks, mouth);
    }

    static TeacherPose speaking(int ticks, int mouth) {
        Eyes eyes = switch (ticks % 163) {
            case 37, 40, 121, 124 -> Eyes.HALF;
            case 38, 39, 122, 123 -> Eyes.CLOSED;
            default -> Eyes.OPEN;
        };
        return new TeacherPose(ticks / 2 % PHASES, eyes, mouth);
    }

    int eyesX()  { return (phase % POSES_PER_ROW * EXPRESSIONS + eyes.ordinal()) * WIDTH; }
    int mouthX() { return (phase % POSES_PER_ROW * EXPRESSIONS + mouth) * WIDTH; }
    int y()      { return phase / POSES_PER_ROW * HEIGHT; }
}
