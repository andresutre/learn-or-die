package dev.everyday.mandarin;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
            assertEquals(card.answer(), practice.model());
            assertEquals(Set.of(card.answer().zh(), card.other()), Set.copyOf(
                    practice.choices().stream().map(LocalPractice.Choice::chinese).toList()));
            assertMatchingReply(practice);
        }
    }

    @Test
    void dailyPracticeAndAllSelectableTutorScenesHaveAnOfflineRound() {
        List<Lesson> lessons = Lesson.load();
        TutorPlan plan = TutorPlan.load(directory.resolve("tutor.json"));
        ReviewBook book = ReviewBook.load(directory.resolve("review.json"));
        for (TutorBridge.Context context : plan.choices("", lessons, book, 1_800_000_000_000L)) {
            LocalPractice practice = LocalPractice.scene(lessons, context, new Random(2));
            assertTrue(practice.choices().size() >= 2, context.scene());
            assertMatchingReply(practice);
        }
    }

    @Test
    void recoveryPracticesTheSelectedSkillAndUsesRelatedRecordedDrillsForTutorOnlyScenes() {
        List<Lesson> lessons = Lesson.load();
        assertEquals("在这儿吃还是打包？", practice(lessons, "cafe", "ordering", "打包，谢谢您。").question().zh());
        assertEquals("三棵就够了。", practice(lessons, "farm", "quantity", "").model().zh());
        assertEquals("下午三点我在家。", practice(lessons, "clinic", "time", "").model().zh());
        assertEquals("火车早上八点半开。", practice(lessons, "transport", "location", "").question().zh());
    }

    private static LocalPractice practice(List<Lesson> lessons, String scene, String skill, String review) {
        return LocalPractice.scene(lessons, new TutorBridge.Context(scene, "", "", skill, 0, review), new Random(2));
    }

    private static void assertMatchingReply(LocalPractice practice) {
        assertEquals(List.of(practice.model().zh()), practice.choices().stream().filter(LocalPractice.Choice::fits)
                .map(LocalPractice.Choice::chinese).toList());
    }
}
