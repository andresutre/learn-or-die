package dev.everyday.mandarin;

enum TutorLanguage {
    ENGLISH("English first", 0),
    BILINGUAL("Bilingual", 1),
    CHINESE_FIRST("Chinese first", 1),
    CHINESE_ONLY("Chinese only", 2);

    private final String label;
    private final int level;

    TutorLanguage(String label, int level) {
        this.label = label;
        this.level = level;
    }

    String label() {
        return label;
    }

    int level() {
        return level;
    }

    int teachingLevel() {
        return englishTask() ? level : CHINESE_ONLY.level;
    }

    boolean englishTask() {
        return this == ENGLISH || this == BILINGUAL;
    }

    TutorLanguage step(int direction) {
        return values()[Math.max(0, Math.min(ordinal() + direction, CHINESE_ONLY.ordinal()))];
    }
}
