package dev.everyday.mandarin;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

record LocalPractice(String title, Lesson.Line question, String goal, List<Choice> choices, Lesson.Line model) {
    record Choice(String chinese, boolean fits) {}

    static LocalPractice world(WorldCard card, Random random) {
        return new LocalPractice(card.event().title(), card.prompt(), "", shuffled(
                List.of(new Choice(card.answer().zh(), true), new Choice(card.other(), false)), random), card.answer());
    }

    static LocalPractice scene(List<Lesson> lessons, TutorBridge.Context context, Random random) {
        return switch (context.scene()) {
            case "social" -> listening("周末见面", "time.meet1430",
                    "确认见面时间", "三点半，门口见。", random);
            case "transport" -> listening("火车站", "time.train0830",
                    "确认火车几点开", "九点半开车。", random);
            case "shopping" -> listening("买衣服", "numbers.price99",
                    "确认外套的价格", "九十块，我买了。", random);
            case "clinic" -> lesson(lessons, "building", 1, context, random);
            case "renting" -> lesson(lessons, "furniture", 1, context, random);
            case "restaurant" -> lesson(lessons, "cafe", context.focus().equals("requests") ? 2 : 0, context, random);
            default -> lesson(lessons, context.scene(), 0, context, random);
        };
    }

    private static LocalPractice lesson(List<Lesson> lessons, String id, int defaultTurn,
                                        TutorBridge.Context context, Random random) {
        Lesson lesson = lessons.stream().filter(candidate -> candidate.id().equals(id)).findFirst().orElseThrow();
        Lesson.Turn turn = lesson.turns().stream()
                .filter(candidate -> candidate.choices().get(candidate.correct()).zh().equals(context.review()))
                .findFirst().orElseGet(() -> lesson.turns().stream()
                        .filter(candidate -> id.equals(context.scene()) && TutorPlan.matchesOfflineFocus(
                                candidate.choices().get(candidate.correct()).zh(), context.focus()))
                        .findFirst().orElse(lesson.turns().get(defaultTurn)));
        List<Choice> choices = new ArrayList<>();
        for (int i = 0; i < turn.choices().size(); i++) {
            choices.add(new Choice(turn.choices().get(i).zh(), i == turn.correct()));
        }
        Immersion.Situation situation = Immersion.scene(id);
        String goal = Immersion.enabled() ? situation.goals().get(lesson.turns().indexOf(turn)) : turn.goal();
        return new LocalPractice(situation.name(), turn.speaker(), goal, shuffled(choices, random),
                turn.choices().get(turn.correct()));
    }

    private static LocalPractice listening(String title, String id, String goal, String alternative, Random random) {
        EarCard card = EarCard.load().stream().filter(candidate -> candidate.id().equals(id)).findFirst().orElseThrow();
        return new LocalPractice(title, card.line(), goal, shuffled(
                List.of(new Choice(card.reply().zh(), true), new Choice(alternative, false)), random), card.reply());
    }

    private static List<Choice> shuffled(List<Choice> choices, Random random) {
        List<Choice> order = new ArrayList<>(choices);
        Collections.shuffle(order, random);
        return List.copyOf(order);
    }
}
