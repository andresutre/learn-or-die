package dev.everyday.mandarin;

final class TutorHint {
    private static final int DELAY_TICKS = 12 * 20;

    private final String text;
    private int idleTicks;
    private boolean seen;

    TutorHint(String guide) {
        text = guide.isEmpty() ? "先说一两个词也可以。" : guide;
    }

    void tick(boolean waiting) {
        if (!waiting) {
            interrupt();
        } else if (!seen && idleTicks < DELAY_TICKS) {
            idleTicks++;
        }
    }

    void interrupt() {
        idleTicks = 0;
    }

    String show() {
        if (idleTicks < DELAY_TICKS) return "";
        seen = true;
        return text;
    }

    boolean seen() {
        return seen;
    }
}
