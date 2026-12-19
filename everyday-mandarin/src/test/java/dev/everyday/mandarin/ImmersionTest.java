package dev.everyday.mandarin;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ImmersionTest {
    @Test
    void recoveryCommandsHandleMandarinPolitenessAndOnlyMatchStandaloneRequests() {
        for (String phrase : List.of("你能再说一遍吗？", "您可以再说一次吗", "不好意思，能不能再说一遍？", "我没听清楚。")) {
            assertEquals(Recovery.Action.REPEAT, Recovery.action(phrase), phrase);
        }
        for (String phrase : List.of("请说慢一点。", "您能说慢点儿吗？", "慢一点说，谢谢")) {
            assertEquals(Recovery.Action.SLOW, Recovery.action(phrase), phrase);
        }
        for (String phrase : List.of("我没听懂。", "这是什么意思？", "听不懂")) {
            assertEquals(Recovery.Action.EXPLAIN, Recovery.action(phrase), phrase);
        }
        for (String phrase : List.of("能不能便宜一点？", "我没听懂，您说的是十四块吗？", "重复买两次", "我要两个苹果", "")) {
            assertEquals(Recovery.Action.NONE, Recovery.action(phrase), phrase);
        }
    }

    @Test
    void challengesHaveDistinctChoicesAndCorrectToneKeys() {
        Set<String> seen = new HashSet<>();
        List<EarCard> cards = EarCard.load();
        for (String group : List.of("objects", "numbers", "time", "tones")) {
            assertTrue(cards.stream().filter(card -> card.group().equals(group)).count() >= 5);
        }
        for (EarCard card : cards) {
            assertTrue(seen.add(card.id()));
            assertTrue(card.id().startsWith(card.group() + "."));
            assertEquals(3, card.options().size());
            assertEquals(3, new HashSet<>(card.options()).size());
            assertTrue(card.options().stream().allMatch(p -> !p.item().isBlank() || !p.label().isBlank()));
            EarCard.Pick correct = card.options().get(card.correct());
            if (card.group().equals("tones")) assertTrue(card.line().py().endsWith(" " + correct.label() + "."));
            if (card.group().equals("objects")) assertTrue(correct.item().startsWith("minecraft:"));
            for (Lesson.Line line : List.of(card.line(), card.reply())) {
                assertTrue(line.zh().matches(".*\\p{IsHan}.*"));
                assertFalse(line.en().isBlank());
                assertFalse(line.py().isBlank());
            }
        }
    }

    @Test
    void everyOfflineChallengeAndTutorStartingGoalHasAChinesePrompt(@TempDir Path temp) {
        var lessons = Lesson.load();
        for (var lesson : lessons) {
            var scene = Immersion.scene(lesson.id());
            assertEquals(lesson.turns().size(), scene.goals().size());
            assertFalse(scene.challenge().isBlank());
            for (int i = 0; i < lesson.turns().size(); i++) {
                var ctx = new TutorBridge.Context(lesson.id(), "", "Review · " + lesson.turns().get(i).goal(), "", 0, "");
                assertEquals(scene.goals().get(i), Immersion.goal(ctx));
            }
        }
        var book = ReviewBook.load(temp.resolve("book.json"));
        var plan = TutorPlan.load(temp.resolve("tutor.json"));
        for (var context : plan.choices("", lessons, book, 0L)) {
            assertTrue(Immersion.goal(context).matches(".*\\p{IsHan}.*"), context.scene());
        }
    }
}
