package dev.everyday.mandarin;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class TutorSpeechTest {
    private static final String TASK = "Ask the price and buy two apples.";
    private static final String QUESTION = "What would you like to buy?";

    @Test
    void englishLeadsThenFadesWhileTheOriginalQuestionStaysInMandarin() {
        var opening = turn("start", "");
        var first = TutorSpeech.lesson(TutorLanguage.ENGLISH, "Review · " + TASK, opening);
        assertTrue(first.englishFirst());
        assertTrue(first.english().startsWith(TASK));
        assertTrue(first.english().endsWith(QUESTION));
        var bilingual = TutorSpeech.lesson(TutorLanguage.BILINGUAL, TASK, opening);
        assertFalse(bilingual.englishFirst());
        assertEquals(QUESTION, bilingual.english());
        var later = TutorSpeech.lesson(TutorLanguage.CHINESE_FIRST, TASK, opening);
        assertTrue(later.englishFirst());
        assertEquals(TASK, later.english());
        assertEquals("", TutorSpeech.lesson(TutorLanguage.CHINESE_ONLY, TASK, opening).english());
        for (TutorLanguage stage : TutorLanguage.values()) {
            assertEquals(opening.zh(), TutorSpeech.lesson(stage, TASK, opening).zh());
        }
    }

    @Test
    void followupsNeverRepeatTheAssignmentOrSpeakCorrectionsThroughTheWrongVoice() {
        var retry = turn("retry", "Use a measure word.");
        var early = TutorSpeech.lesson(TutorLanguage.ENGLISH, TASK, retry);
        assertTrue(early.english().startsWith("Use a measure word."));
        assertFalse(early.english().contains(TASK));
        assertEquals(QUESTION, TutorSpeech.lesson(TutorLanguage.ENGLISH, TASK,
                turn("retry", "Try using 个.")).english());
        assertEquals("", TutorSpeech.lesson(TutorLanguage.CHINESE_FIRST, TASK, retry).english());
        assertEquals("", TutorSpeech.lesson(TutorLanguage.CHINESE_ONLY, TASK, retry).english());
    }

    @Test
    void offlineTutorUsesItsActualExerciseAtEveryLevel(@TempDir Path directory) {
        var lessons = Lesson.load();
        var plan = TutorPlan.load(directory.resolve("tutor.json"));
        var book = ReviewBook.load(directory.resolve("review.json"));
        for (var context : plan.choices("", lessons, book, 1_800_000_000_000L)) {
            var practice = LocalPractice.scene(lessons, context, new Random(1));
            var speech = TutorSpeech.offline(TutorLanguage.ENGLISH, practice);
            assertTrue(speech.english().startsWith(practice.englishGoal()));
            assertFalse(practice.englishGoal().isBlank());
            assertTrue(speech.english().endsWith(practice.question().en()));
            assertTrue(speech.english().length() <= 280);
            assertFalse(speech.english().matches(".*[0-9].*"));
            assertEquals(practice.question().zh(), speech.zh());
            assertEquals("", TutorSpeech.offline(TutorLanguage.CHINESE_ONLY, practice).english());
        }
    }

    private static TutorBridge.Turn turn(String result, String note) {
        return new TutorBridge.Turn("想买点什么？", "Xiǎng mǎi diǎn shénme?", QUESTION,
                note, "", result, "price", "", false, "想想要买什么");
    }
}
