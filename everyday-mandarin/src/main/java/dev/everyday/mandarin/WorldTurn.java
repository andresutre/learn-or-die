package dev.everyday.mandarin;

import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import com.google.gson.reflect.TypeToken;

final class WorldTurn {
    enum Stage { THOUGHT, QUESTION, RETRY, MODEL, CORRECT }
    enum Help {
        NONE, HINT, PINYIN, MEANING;

        boolean manual() { return this == PINYIN || this == MEANING; }
    }

    private static final Pattern PUNCTUATION = Pattern.compile("[\\p{P}\\p{Z}\\s]");
    private static final Map<WorldEvent, List<Lesson.Line>> THOUGHTS = Lesson.read("thoughts",
            new TypeToken<Map<WorldEvent, List<Lesson.Line>>>() {}.getType());

    final WorldEvent event;
    final WorldCard card;
    final boolean firstCorrect;
    private Stage stage;
    private Lesson.Line line;
    private Help help = Help.NONE;
    private int ticks;
    private int age;
    private int delay;
    private int quietTicks;

    static List<Lesson.Line> thoughts(WorldEvent event) {
        return THOUGHTS.get(event);
    }

    WorldTurn(WorldEvent event, Lesson.Line thought) {
        this.event = event;
        this.card = null;
        this.firstCorrect = false;
        show(Stage.THOUGHT, thought);
    }

    WorldTurn(WorldCard card, boolean firstCorrect) {
        this.card = card;
        this.event = card.event();
        this.firstCorrect = firstCorrect;
        show(Stage.QUESTION, card.prompt());
    }

    private void show(Stage next, Lesson.Line text) {
        stage = next;
        line = text;
        help = Help.NONE;
        ticks = asking() ? 320 : 115;
        age = 0;
        delay = asking() ? 42 : 0;
    }

    Stage stage() { return stage; }
    Lesson.Line line() { return line; }
    Help help() { return help; }
    int ticks() { return ticks; }
    int age() { return age; }
    boolean asking() { return stage == Stage.QUESTION || stage == Stage.RETRY; }
    boolean choicesVisible() { return asking() && delay == 0; }
    boolean canYieldToAction() { return stage == Stage.THOUGHT && !help.manual(); }

    String displayDetail() {
        if (stage == Stage.QUESTION && help == Help.NONE && quietTicks >= 9 * 20) {
            help = Help.HINT;
        }
        return switch (help) {
            case NONE -> "";
            case HINT -> card.clue();
            case PINYIN -> line.py();
            case MEANING -> line.en();
        };
    }

    boolean advance(boolean quiet) {
        age++;
        if (delay > 0) delay--;
        if (stage == Stage.QUESTION && help == Help.NONE) {
            quietTicks = quiet ? quietTicks + 1 : 0;
        }
        return --ticks > 0;
    }

    void extend() {
        ticks = Math.max(ticks, asking() ? 220 : 110);
    }

    void explain() {
        help = help.manual() ? Help.MEANING : Help.PINYIN;
        delay = 0;
        extend();
    }

    boolean matches(String input) {
        return asking() && PUNCTUATION.matcher(input).replaceAll("")
                .equals(PUNCTUATION.matcher(card.answer().zh()).replaceAll(""));
    }

    void answer(boolean correct, boolean spoken, boolean heard, boolean listenFirst, PracticeLog log, long now) {
        if (!choicesVisible()) return;
        if (stage == Stage.QUESTION) {
            boolean helped = !heard || !listenFirst || help != Help.NONE;
            log.record(PracticeLog.Skill.LISTEN, "world." + card.id(), correct, helped, now);
        }
        if (spoken && correct) {
            log.record(PracticeLog.Skill.SPEAK, "world." + card.id(), true, true, now);
        }
        if (correct) {
            show(Stage.CORRECT, card.answer());
        } else if (stage == Stage.QUESTION) {
            show(Stage.RETRY, card.simpler());
        } else {
            show(Stage.MODEL, card.answer());
        }
    }
}
