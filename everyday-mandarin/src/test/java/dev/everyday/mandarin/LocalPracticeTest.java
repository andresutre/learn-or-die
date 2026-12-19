package dev.everyday.mandarin;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LocalPracticeTest {
    @TempDir
    Path directory;

    @Test
    void recentEventsUseTheirOwnRecordedQuestionAndReplies() {
        WorldDeck deck = new WorldDeck(WorldCard.load(), PracticeLog.load(directory.resolve("practice.tsv")),
                new Random(7));
        for (WorldEvent event : WorldEvent.values()) {
            WorldCard card = deck.next(event, 1_800_000_000_000L);
            assertNotNull(card, event.name());
            LocalPractice practice = LocalPractice.world(card, new Random(2));
            assertEquals(event.title(), practice.title());
            assertEquals(card.prompt(), practice.question());
            assertEquals(card.clue(), practice.hint());
            assertClue(practice);
            assertEquals(card.answer(), practice.model());
            assertEquals(Set.of(card.answer().zh(), card.other()), Set.copyOf(
                    practice.choices().stream().map(LocalPractice.Choice::chinese).toList()));
            assertMatchingReply(practice);
        }
    }

    @Test
    void everyOfflineQuestionHasAShortChineseClueThatLeavesTheReplyOpen() {
        for (WorldCard card : WorldCard.load()) {
            assertClue(LocalPractice.world(card, new Random(2)));
            assertFalse(card.clue().equals(card.simpler().zh()));
        }
        List<Lesson> lessons = Lesson.load();
        for (var lesson : lessons) {
            for (var turn : lesson.turns()) {
                String answer = turn.choices().get(turn.correct()).zh();
                var practice = practice(lessons, lesson.id(), "", answer);
                assertEquals(turn.speaker(), practice.question());
                assertClue(practice);
            }
        }
        for (String id : LocalPractice.DIALOGUES.keySet()) {
            assertClue(practice(lessons, id, "", ""));
        }
        assertEquals("想在店里吃吗？", practice(lessons, "cafe", "", "打包，谢谢您。").hint());
        assertEquals("约的是哪一天？", practice(lessons, "clinic", "", "").hint());
    }

    private static void assertClue(LocalPractice practice) {
        String hint = practice.hint();
        assertNotNull(hint, practice.question().zh());
        assertTrue(hint.matches("[\\p{IsHan}，。？、]{1,14}"), hint);
        assertFalse(hint.equals(practice.goal()));
        assertFalse(hint.equals(practice.question().zh()));
        for (var choice : practice.choices()) assertFalse(hint.contains(choice.chinese()));
    }

    @Test
    void onlyFocusedUnansweredTimeCountsAndAgainStartsFresh() {
        var round = new LocalPractice.Round();
        for (int i = 0; i < 239; i++) round.tick(true, true);
        for (int i = 0; i < 400; i++) round.tick(false, true);
        for (int i = 0; i < 239; i++) round.tick(true, true);
        assertFalse(round.hintVisible());
        round.tick(true, true);
        assertTrue(round.hintVisible());
        round.choose(new LocalPractice.Choice("好。", true));
        for (int i = 0; i < 400; i++) round.tick(true, true);
        assertFalse(round.hintVisible());
        round.again();
        for (int i = 0; i < 239; i++) round.tick(true, true);
        assertFalse(round.hintVisible());
        round.tick(true, true);
        assertTrue(round.hintVisible());
    }

    @Test
    void manualHelpAndReplayTakePriorityAndGuidanceCanBeDisabled() {
        var round = new LocalPractice.Round();
        for (int i = 0; i < 400; i++) round.tick(true, false);
        assertFalse(round.hintVisible());
        for (int i = 0; i < 239; i++) round.tick(true, true);
        round.replay();
        round.tick(true, true);
        assertFalse(round.hintVisible());
        round.toggleHelp();
        for (int i = 0; i < 400; i++) round.tick(true, true);
        assertTrue(round.meaning());
        assertFalse(round.hintVisible());
        round.toggleHelp();
        for (int i = 0; i < 400; i++) round.tick(true, true);
        assertFalse(round.meaning());
        assertFalse(round.hintVisible());
    }

    @Test
    void dailyPracticeAndAllSelectableTutorScenesHaveAnOfflineRound() {
        List<Lesson> lessons = Lesson.load();
        TutorPlan plan = TutorPlan.load(directory.resolve("tutor.json"));
        ReviewBook book = ReviewBook.load(directory.resolve("review.json"));
        for (TutorBridge.Context context : plan.choices("", lessons, book, 1_800_000_000_000L)) {
            LocalPractice practice = LocalPractice.scene(lessons, context, new Random(2));
            assertTrue(practice.choices().size() >= 2, context.scene());
            assertEquals(Immersion.scene(context.scene()).name(), practice.title());
            assertMatchingReply(practice);
        }
    }

    @Test
    void recoveryUsesTheSelectedSkillAndRecordedScene() {
        List<Lesson> lessons = Lesson.load();
        assertEquals("在这儿吃还是打包？", practice(lessons, "cafe", "ordering", "打包，谢谢您。").question().zh());
        assertEquals("三棵就够了。", practice(lessons, "farm", "quantity", "").model().zh());
        assertEquals("明天下午可以吗？", practice(lessons, "clinic", "time", "").model().zh());
        assertEquals("请问，在哪个站台上车？", practice(lessons, "transport", "location", "").model().zh());
        assertEquals("每个月的房租是多少？", practice(lessons, "renting", "price", "").model().zh());
    }

    private static LocalPractice practice(List<Lesson> lessons, String scene, String skill, String review) {
        return LocalPractice.scene(lessons, new TutorBridge.Context(scene, "", "", skill, 0, review), new Random(2));
    }

    private static void assertMatchingReply(LocalPractice practice) {
        assertEquals(List.of(practice.model().zh()), practice.choices().stream().filter(LocalPractice.Choice::fits)
                .map(LocalPractice.Choice::chinese).toList());
    }
}
