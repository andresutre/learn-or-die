package dev.everyday.mandarin;

import java.util.List;

record ActionLesson(String id, String verb, Lesson.Line line, String tip, Lesson.Line example, WorldCard question) {
    private static final List<ActionLesson> ACTIONS = List.of(Lesson.read("actions", ActionLesson[].class));

    static List<ActionLesson> load() {
        return ACTIONS;
    }

    static ActionLesson find(String id) {
        for (ActionLesson action : ACTIONS) {
            if (action.id().equals(id)) return action;
        }
        return null;
    }
}
