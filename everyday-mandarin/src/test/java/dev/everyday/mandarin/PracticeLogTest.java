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
import java.util.Random;

import static dev.everyday.mandarin.PracticeLog.Skill.LISTEN;
import static dev.everyday.mandarin.PracticeLog.Skill.READ;
import static dev.everyday.mandarin.PracticeLog.Skill.RECALL;
import static dev.everyday.mandarin.PracticeLog.Skill.SPEAK;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class PracticeLogTest {
    private static final long NOW = 1_800_000_000_000L;
    private static final long DAY = Duration.ofDays(1).toMillis();
    private static final String APPLE = "objects.apple";
    private static final String RICE = "objects.rice";
    private static final String COFFEE = "objects.coffee";
    private static final String CLOCK = "time.three";
    private static final String FORMAT = "everyday-mandarin-practice-v1\n";

    @TempDir
    Path directory;

    @Test
    void persistsIndependentHelpedAndWrongAttemptsBySkill() {
        Path file = directory.resolve("config/practice.tsv");
        PracticeLog log = PracticeLog.load(file);
        assertNull(log.error());
        log.record(LISTEN, APPLE, true, false, NOW);
        log.record(LISTEN, APPLE, true, true, NOW);
        log.record(LISTEN, RICE, false, true, NOW);
        log.record(SPEAK, APPLE, true, true, NOW);
        log.record(READ, "offline.market.0", true, false, NOW);
        log.record(RECALL, "ai.recall", false, false, NOW);

        PracticeLog reloaded = PracticeLog.load(file);
        assertNull(reloaded.error());
        assertEquals(new PracticeLog.Totals(3, 1, 1), reloaded.totals(LISTEN));
        assertEquals(new PracticeLog.Totals(1, 0, 1), reloaded.totals(SPEAK));
        assertEquals(new PracticeLog.Totals(1, 1, 0), reloaded.totals(READ));
        assertEquals(new PracticeLog.Totals(1, 0, 0), reloaded.totals(RECALL));
    }

    @Test
    void prioritizesRetryThenDueThenUnseenBeforeEarlyReviews() {
        Path file = directory.resolve("practice.tsv");
        PracticeLog log = PracticeLog.load(file);
        log.record(LISTEN, APPLE, true, false, NOW);
        log.record(LISTEN, RICE, false, false, NOW + 1);
        log.record(LISTEN, COFFEE, true, true, NOW + 2);
        log.record(LISTEN, CLOCK, true, false, NOW + DAY - 1);
        log.record(SPEAK, "tones.ma", false, false, NOW);

        PracticeLog reloaded = PracticeLog.load(file);
        List<String> available = List.of(CLOCK, APPLE, "tones.ma", COFFEE, RICE, APPLE);
        assertEquals(List.of(RICE, COFFEE, APPLE, "tones.ma", CLOCK),
                reloaded.select(available, 7, NOW + DAY, new Random(7)));
        assertEquals(List.of(RICE, COFFEE, "tones.ma"),
                reloaded.select(available, 3, NOW + DAY, new Random(7)));
        assertEquals(List.of(RICE), reloaded.select(available, 1, NOW + DAY, new Random(7)));
        assertEquals(List.of(), reloaded.select(available, 0, NOW + DAY, new Random(7)));
    }

    @Test
    void earlyDrillingDoesNotDelayReviewOrAdvanceInterval() {
        PracticeLog log = PracticeLog.load(directory.resolve("practice.tsv"));
        log.record(LISTEN, APPLE, true, false, NOW);
        log.record(LISTEN, APPLE, true, false, NOW + DAY - 1);
        assertEquals(List.of(RICE), log.select(List.of(APPLE, RICE), 1, NOW + DAY - 1, new Random(7)));
        assertEquals(List.of(APPLE), log.select(List.of(APPLE, RICE), 1, NOW + DAY, new Random(7)));

        log.record(LISTEN, APPLE, true, false, NOW + DAY);
        log.record(LISTEN, APPLE, true, false, NOW + DAY + 1);
        assertEquals(List.of(RICE), log.select(List.of(APPLE, RICE), 1, NOW + 4 * DAY - 1, new Random(7)));
        assertEquals(List.of(APPLE), log.select(List.of(APPLE, RICE), 1, NOW + 4 * DAY, new Random(7)));
    }

    @Test
    void helpedReviewReturnsToRetryAndRestartsSpacing() {
        PracticeLog log = PracticeLog.load(directory.resolve("practice.tsv"));
        log.record(LISTEN, APPLE, true, false, NOW);
        log.record(LISTEN, APPLE, true, false, NOW + DAY);
        long review = NOW + 4 * DAY;
        log.record(LISTEN, APPLE, true, true, review);
        assertEquals(List.of(APPLE), log.select(List.of(APPLE, RICE), 1, review, new Random(7)));

        log.record(LISTEN, APPLE, true, false, review + 1);
        assertEquals(List.of(RICE), log.select(List.of(APPLE, RICE), 1, review + DAY, new Random(7)));
        assertEquals(List.of(APPLE), log.select(List.of(APPLE, RICE), 1, review + DAY + 1, new Random(7)));
    }

    @Test
    void rotatesEarlyReviewTowardTheLeastPracticedCard() {
        PracticeLog log = PracticeLog.load(directory.resolve("practice.tsv"));
        log.record(LISTEN, APPLE, true, false, NOW);
        log.record(LISTEN, APPLE, true, false, NOW + 1);
        log.record(LISTEN, RICE, true, false, NOW + 2);
        assertEquals(List.of(RICE), log.select(List.of(APPLE, RICE), 1, NOW + 2, new Random(7)));
    }

    @Test
    void acceptsOnlyStableContentIds() {
        Path file = directory.resolve("practice.tsv");
        PracticeLog log = PracticeLog.load(file);
        log.record(LISTEN, "我想喝水", true, false, NOW);
        log.record(LISTEN, "wo xiang he shui", true, false, NOW);
        log.record(LISTEN, "objects.apple\nREAD", true, false, NOW);
        assertFalse(Files.exists(file));
        assertEquals(List.of(APPLE), log.select(List.of(APPLE, "我想喝水", "wo xiang he shui"), 3, NOW, new Random(7)));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "", "everyday-mandarin-practice-v2\n",
            FORMAT + "LISTEN\tobjects.apple\t1\t1\t0\t1\t1",
            FORMAT + "LISTEN\tobjects.apple\t1\t1\t1\t1\t0\n",
            FORMAT + "LISTEN\tobjects.apple\t1\t1\t0\t6\t0\n",
            FORMAT + "LISTEN\tobjects.apple\t1\t0\t0\t0\t-1\n",
            FORMAT + "SPEAK\tobjects.apple\t1\t1\t0\t1\t2\n",
            FORMAT + "LISTEN\tobjects.apple\t1\t0\t0\t0\t0\nLISTEN\tobjects.apple\t1\t0\t0\t0\t0\n"
    })
    void preservesMalformedFilesAndKeepsSessionProgress(String original) throws IOException {
        Path file = directory.resolve("practice.tsv");
        Files.writeString(file, original);
        PracticeLog log = PracticeLog.load(file);

        assertNotNull(log.error());
        assertEquals(new PracticeLog.Totals(0, 0, 0), log.totals(LISTEN));
        log.record(LISTEN, APPLE, true, false, NOW);
        assertEquals(new PracticeLog.Totals(1, 1, 0), log.totals(LISTEN));
        assertNotNull(log.error());
        assertEquals(original, Files.readString(file));
    }

    @Test
    void keepsCurrentAttemptsAndRetriesAfterWriteFailure() throws IOException {
        Path file = directory.resolve("practice.tsv");
        PracticeLog log = PracticeLog.load(file);
        Files.createDirectory(file);
        log.record(LISTEN, APPLE, true, false, NOW);
        assertNotNull(log.error());
        assertEquals(new PracticeLog.Totals(1, 1, 0), log.totals(LISTEN));

        Files.delete(file);
        log.record(LISTEN, RICE, true, true, NOW);
        assertNull(log.error());
        assertEquals(new PracticeLog.Totals(2, 1, 1), PracticeLog.load(file).totals(LISTEN));
    }
}
