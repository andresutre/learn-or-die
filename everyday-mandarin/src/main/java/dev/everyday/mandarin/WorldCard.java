package dev.everyday.mandarin;

import java.util.List;

record WorldCard(String id, WorldEvent event, String skill, int level, Lesson.Line prompt,
                 Lesson.Line answer, String other, Lesson.Line simpler, String clue) {
    private static final List<WorldCard> CARDS = List.of(Lesson.read("world", WorldCard[].class));

    static List<WorldCard> load() {
        return CARDS;
    }
}
