package dev.everyday.mandarin;

import com.google.gson.reflect.TypeToken;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;

record LocalPractice(String title, Lesson.Line question, String goal, String englishGoal, String hint,
                     List<Choice> choices, Lesson.Line model) {
    record Choice(String chinese, boolean fits) {}
    record Dialogue(String goal, String englishGoal, Lesson.Line question, Lesson.Line answer, String other) {}

    static final class Round {
        private enum Help { WAITING, HINT, MEANING, HIDDEN }

        private Choice selection;
        private Help help = Help.WAITING;
        private int quietTicks;

        Choice selection() { return selection; }
        boolean meaning() { return help == Help.MEANING; }
        boolean hintVisible() { return selection == null && help == Help.HINT; }

        void tick(boolean focused, boolean guidance) {
            if (selection != null || help != Help.WAITING) return;
            quietTicks = focused && guidance ? quietTicks + 1 : 0;
            if (quietTicks == 12 * 20) help = Help.HINT;
        }

        void replay() { quietTicks = 0; }
        void toggleHelp() { help = meaning() ? Help.HIDDEN : Help.MEANING; }

        boolean choose(Choice choice) {
            if (selection != null) return false;
            selection = choice;
            return true;
        }

        void again() {
            selection = null;
            help = Help.WAITING;
            quietTicks = 0;
        }
    }

    static final Map<String, Dialogue> DIALOGUES = Map.copyOf(Lesson.read("offline",
            new TypeToken<Map<String, Dialogue>>() {}.getType()));
    private static final Map<String, String> CLUES = Lesson.read("clues",
            new TypeToken<Map<String, String>>() {}.getType());

    static LocalPractice world(WorldCard card, Random random) {
        return new LocalPractice(card.event().title(), card.prompt(), "", "", card.clue(), shuffled(
                List.of(new Choice(card.answer().zh(), true), new Choice(card.other(), false)), random), card.answer());
    }

    static LocalPractice scene(List<Lesson> lessons, TutorBridge.Context context, Random random) {
        String id = context.scene();
        Immersion.Situation situation = Immersion.scene(id);
        Dialogue dialogue = DIALOGUES.get(id);
        if (dialogue != null) {
            return new LocalPractice(situation.name(), dialogue.question(), dialogue.goal(), dialogue.englishGoal(),
                    CLUES.get(dialogue.question().zh()), shuffled(
                    List.of(new Choice(dialogue.answer().zh(), true), new Choice(dialogue.other(), false)), random),
                    dialogue.answer());
        }
        Lesson lesson = lessons.stream().filter(candidate -> candidate.id().equals(id)).findFirst().orElseThrow();
        Lesson.Turn turn = lesson.turns().stream()
                .filter(candidate -> candidate.choices().get(candidate.correct()).zh().equals(context.review()))
                .findFirst().orElseGet(() -> lesson.turns().stream()
                        .filter(candidate -> TutorPlan.matchesOfflineFocus(
                                candidate.choices().get(candidate.correct()).zh(), context.focus()))
                        .findFirst().orElse(lesson.turns().get(0)));
        List<Choice> choices = new ArrayList<>();
        for (int i = 0; i < turn.choices().size(); i++) {
            choices.add(new Choice(turn.choices().get(i).zh(), i == turn.correct()));
        }
        String goal = situation.goals().get(lesson.turns().indexOf(turn));
        return new LocalPractice(situation.name(), turn.speaker(), goal, turn.goal(), CLUES.get(turn.speaker().zh()),
                shuffled(choices, random), turn.choices().get(turn.correct()));
    }

    private static List<Choice> shuffled(List<Choice> choices, Random random) {
        List<Choice> order = new ArrayList<>(choices);
        Collections.shuffle(order, random);
        return List.copyOf(order);
    }
}
