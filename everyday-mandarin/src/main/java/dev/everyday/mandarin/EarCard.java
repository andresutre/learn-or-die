package dev.everyday.mandarin;

import java.util.List;

record EarCard(String id, String group, Lesson.Line line, List<Pick> options, int correct, Lesson.Line reply) {
    record Pick(String item, String label) {}

    static List<EarCard> load() {
        EarCard[] cards = Lesson.read("ear", EarCard[].class);
        return List.of(cards);
    }
}
