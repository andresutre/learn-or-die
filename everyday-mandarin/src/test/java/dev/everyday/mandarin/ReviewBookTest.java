package dev.everyday.mandarin;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class ReviewBookTest {
    private static final long NOW = 1_800_000_000_000L;
    private static final long DAY = Duration.ofDays(1).toMillis();
    private static final long RETRY = Duration.ofMinutes(10).toMillis();
    private static final List<Lesson> LESSONS = Lesson.load();
    private static final Lesson MARKET = LESSONS.get(0);
    private static final Lesson CAFE = LESSONS.get(1);

    @TempDir
    Path directory;

    @Test
    void aHintDoesNotEraseLearningOrAdvanceTheInterval() {
        Path file = directory.resolve("progress.json");
        ReviewBook book = ReviewBook.load(file);
        book.answer(MARKET, 0, true, NOW);
        book.answer(MARKET, 0, true, NOW + 100, true);
        assertEquals(List.of(), book.due(LESSONS, NOW + RETRY + 100));
        book.answer(MARKET, 0, true, NOW + DAY, true);
        ReviewBook saved = ReviewBook.load(file);
        assertEquals(1, saved.level(MARKET, 0));
        assertEquals(List.of(new ReviewBook.Card(MARKET, 0)), saved.due(LESSONS, NOW + DAY + RETRY));
        saved.answer(MARKET, 0, true, NOW + DAY + RETRY);
        assertEquals(2, saved.level(MARKET, 0));
    }

    @Test
    void retainsProgressWhenTurnsAreReordered() {
        Path file = directory.resolve("config").resolve("progress.json");
        ReviewBook book = ReviewBook.load(file);
        assertNull(book.error());
        book.answer(MARKET, 0, true, NOW);
        book.answer(MARKET, 0, true, NOW + DAY);
        book.answer(MARKET, 1, false, NOW);

        Lesson reordered = new Lesson(MARKET.id(), MARKET.title(),
                List.of(MARKET.turns().get(1), MARKET.turns().get(0), MARKET.turns().get(2)),
                MARKET.practice(), MARKET.example());
        ReviewBook reloaded = ReviewBook.load(file);
        assertNull(reloaded.error());
        assertEquals(1, reloaded.learned(reordered));
        assertEquals(0, reloaded.level(reordered, 0));
        assertEquals(2, reloaded.level(reordered, 1));
        assertEquals(List.of(new ReviewBook.Card(reordered, 0)), reloaded.due(List.of(reordered), NOW + RETRY));
        assertEquals(List.of(new ReviewBook.Card(reordered, 0), new ReviewBook.Card(reordered, 1)),
                reloaded.due(List.of(reordered), NOW + DAY * 4));
    }

    @Test
    void increasesIntervalsAndFadesHintsOnlyOnDueCorrectAnswers() {
        ReviewBook book = ReviewBook.load(directory.resolve("progress.json"));
        assertEquals(0, book.level(MARKET, 0));
        assertEquals(List.of(), book.due(LESSONS, NOW));

        long due = NOW;
        int level = 0;
        for (int days : List.of(1, 3, 7, 14, 30, 30)) {
            book.answer(MARKET, 0, true, due);
            level = Math.min(2, level + 1);
            assertEquals(level, book.level(MARKET, 0));

            book.answer(MARKET, 0, true, due + 1);
            assertEquals(level, book.level(MARKET, 0));
            due += DAY * days;
            assertEquals(List.of(), book.due(LESSONS, due - 1));
            assertEquals(List.of(new ReviewBook.Card(MARKET, 0)), book.due(LESSONS, due));
        }
    }

    @Test
    void wrongAnswerRestoresHintsAndSchedulesTenMinuteRetry() {
        ReviewBook book = ReviewBook.load(directory.resolve("progress.json"));
        book.answer(MARKET, 0, true, NOW);

        long wrongAnswer = NOW + DAY;
        book.answer(MARKET, 0, false, wrongAnswer);
        assertEquals(0, book.learned(MARKET));
        assertEquals(0, book.level(MARKET, 0));

        long retry = wrongAnswer + RETRY;
        book.answer(MARKET, 0, true, retry - 1);
        assertEquals(0, book.level(MARKET, 0));
        assertEquals(List.of(), book.due(LESSONS, retry - 1));
        assertEquals(List.of(new ReviewBook.Card(MARKET, 0)), book.due(LESSONS, retry));

        book.answer(MARKET, 0, true, retry);
        assertEquals(1, book.learned(MARKET));
        assertEquals(1, book.level(MARKET, 0));
        assertEquals(List.of(), book.due(LESSONS, retry + DAY - 1));
        assertEquals(List.of(new ReviewBook.Card(MARKET, 0)), book.due(LESSONS, retry + DAY));
    }

    @Test
    void ordersAttemptedCardsByDueTimeAndBreaksTiesInLessonOrder() {
        ReviewBook book = ReviewBook.load(directory.resolve("progress.json"));
        book.answer(CAFE, 0, false, NOW + 1);
        book.answer(MARKET, 2, false, NOW + 1);
        book.answer(MARKET, 0, false, NOW + 1);
        book.answer(CAFE, 1, false, NOW);

        assertEquals(List.of(new ReviewBook.Card(CAFE, 1)), book.due(LESSONS, NOW + RETRY));
        assertEquals(List.of(new ReviewBook.Card(CAFE, 1), new ReviewBook.Card(MARKET, 0),
                        new ReviewBook.Card(MARKET, 2), new ReviewBook.Card(CAFE, 0)),
                book.due(LESSONS, NOW + RETRY + 1));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "[", "null", "[] trailing",
            "[{lessonId:'market',phrase:'苹果多少钱一个？',step:1,dueMillis:2}]",
            "[{\"lessonId\":\"market\",\"phrase\":\"苹果多少钱一个？\",\"step\":1}]",
            "[{\"lessonId\":\"market\",\"phrase\":\"苹果多少钱一个？\",\"step\":2.5,\"dueMillis\":2}]"})
    void preservesAnUnreadableSaveWhileTrackingSessionProgress(String original) throws IOException {
        Path file = directory.resolve("progress.json");
        Files.writeString(file, original);

        ReviewBook book = ReviewBook.load(file);
        assertNotNull(book.error());
        book.answer(MARKET, 0, true, NOW);
        assertEquals(1, book.level(MARKET, 0));
        assertNotNull(book.error());
        assertEquals(original, Files.readString(file));
    }

    @Test
    void retriesSavingAfterWriteFailure() throws IOException {
        Path file = directory.resolve("progress.json");
        ReviewBook book = ReviewBook.load(file);
        Files.createDirectory(file);

        book.answer(MARKET, 0, true, NOW);
        assertNotNull(book.error());
        assertEquals(1, book.level(MARKET, 0));

        Files.delete(file);
        book.answer(MARKET, 1, true, NOW);
        assertNull(book.error());
        assertEquals(2, ReviewBook.load(file).learned(MARKET));
    }
}
