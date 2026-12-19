package dev.everyday.mandarin;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TutorPlanTest {
    private static final long NOW = 1_800_000_000_000L;
    private static final long DAY = Duration.ofDays(1).toMillis();
    private static final long RETRY = Duration.ofMinutes(10).toMillis();
    private static final List<Lesson> LESSONS = Lesson.load();

    @TempDir
    Path directory;
    Path file;
    ReviewBook book;

    @BeforeEach
    void setUp() {
        file = directory.resolve("tutor.json");
        book = ReviewBook.load(directory.resolve("offline.json"));
    }

    @Test
    void dailyPracticeUsesAnOutstandingWorldSkillWithoutSendingWorldDataOrReplacingDueTutorReviews() {
        var plan = TutorPlan.load(file);
        var task = plan.choices("kitchen", LESSONS, book, NOW, List.of("quantity")).get(0);
        assertEquals("quantity", task.focus());
        assertEquals("kitchen", task.scene());
        assertEquals("", task.review());
        assertEquals("Ask your friend to crack three eggs.", task.goal());
        plan.record(task, turn("pass", "quantity", "我要两个"), NOW);
        var other = plan.choices("farm", LESSONS, book, NOW, List.of("quantity", "directions"));
        assertEquals("directions", other.get(0).focus());
        plan.record(task, turn("retry", "quantity", "我要两个"), NOW);
        assertEquals("quantity", plan.choices("market", LESSONS, book, NOW, List.of("price")).get(0).focus());
    }

    @Test
    void keepsManualSceneOrderWhenDailyChoiceChanges() {
        TutorPlan plan = TutorPlan.load(file);
        assertNull(plan.error());
        var choices = plan.choices("animals", LESSONS, book, NOW);
        assertEquals("animals", choices.get(0).scene());
        assertEquals(List.of("market", "cafe", "directions", "farm", "kitchen", "animals",
                        "furniture", "building", "shopping", "clinic", "renting", "social", "transport", "restaurant"),
                choices.subList(1, choices.size()).stream().map(TutorBridge.Context::scene).toList());
        assertEquals(choices.subList(1, choices.size()), plan.choices(
                "unknown", List.of(), book, NOW).subList(1, choices.size()));
        assertTrue(choices.get(10).goal().contains("routine appointment"));
    }

    @Test
    void usesAMissedOfflineTurnBeforeItsReviewTimerAndKeepsOfflineProgressIntact() throws IOException {
        Lesson cafe = LESSONS.get(1);
        book.answer(cafe, 2, false, NOW);
        String offline = Files.readString(directory.resolve("offline.json"));
        TutorPlan plan = TutorPlan.load(file);

        var exercise = plan.choices("market", LESSONS, book, NOW).get(0);
        assertEquals("cafe", exercise.scene());
        assertEquals("requests", exercise.focus());
        assertEquals("Review · Ask for no chili at all.", exercise.goal());
        assertEquals("请别放辣椒。", exercise.review());
        assertEquals(0, exercise.level());
        assertEquals(offline, Files.readString(directory.resolve("offline.json")));
        assertFalse(Files.exists(file));
    }

    @Test
    void dailyPracticesAllEightSkillsBeforeReturningToAnExistingOne() {
        TutorPlan plan = TutorPlan.load(file);
        Set<String> skills = new HashSet<>();
        for (int i = 0; i < 8; i++) {
            var daily = plan.choices("", LESSONS, book, NOW + i).get(0);
            assertTrue(skills.add(daily.focus()));
            plan.record(daily, turn("pass", daily.focus(), ""), NOW + i);
        }
        assertEquals(Set.of("price", "quantity", "ordering", "directions", "time",
                "requests", "description", "location"), skills);
    }

    @Test
    void transfersAnAssessedWeaknessToAnotherContextAfterReload() {
        TutorPlan plan = TutorPlan.load(file);
        var market = plan.choices("", LESSONS, book, NOW).get(1);
        plan.record(market, turn("retry", "quantity", "一共几个"), NOW);
        book.answer(LESSONS.get(2), 0, false, NOW);

        TutorPlan reloaded = TutorPlan.load(file);
        assertNull(reloaded.error());
        var exercise = reloaded.choices("farm", LESSONS, book, NOW).get(0);
        assertEquals("farm", exercise.scene());
        assertEquals("quantity", exercise.focus());
        assertEquals("Retry · Ask for four cucumber seedlings.", exercise.goal());
        assertEquals("一共几个", exercise.review());
        assertEquals(0, exercise.level());
        assertEquals("Today 0/3 unaided · 1 to review", reloaded.summary(NOW));
    }

    @Test
    void transfersContextSpecificVocabularyWhereItStillFits() {
        TutorPlan plan = TutorPlan.load(file);
        var cafe = plan.choices("", LESSONS, book, NOW).get(2);
        plan.record(cafe, turn("retry", "requests", "请别放"), NOW);

        var exercise = plan.choices("farm", LESSONS, book, NOW).get(0);
        assertEquals("restaurant", exercise.scene());
        assertEquals("requests", exercise.focus());
        assertEquals("请别放", exercise.review());
        assertTrue(exercise.goal().contains("without chili"));
    }

    @Test
    void raisesRecallLevelOnlyOnSpacedSuccessAndBringsHintsBackAfterAMiss() {
        TutorPlan plan = TutorPlan.load(file);
        var market = plan.choices("", LESSONS, book, NOW).get(1);
        plan.record(market, turn("pass", "price", "多少钱"), NOW);
        plan.record(market, turn("pass", "price", "多少钱"), NOW + 1);
        assertEquals(1, plan.choices("", LESSONS, book, NOW).get(1).level());
        assertEquals("Today 2/3 unaided · 0 to review", plan.summary(NOW));

        TutorPlan reloaded = TutorPlan.load(file);
        assertEquals("Today 2/3 unaided · 0 to review", reloaded.summary(NOW));
        assertEquals("Today 0/3 unaided · 1 to review", reloaded.summary(NOW + DAY));
        var recall = reloaded.choices("shopping", LESSONS, book, NOW + DAY).get(0);
        assertEquals("shopping", recall.scene());
        assertEquals(1, recall.level());
        assertTrue(recall.goal().startsWith("Recall · "));
        reloaded.record(recall, turn("pass", "price", "多少钱"), NOW + DAY);
        assertEquals(2, reloaded.choices("", LESSONS, book, NOW + DAY).get(1).level());

        reloaded.record(recall, turn("retry", "price", "多少钱"), NOW + DAY + 1);
        var retry = reloaded.choices("", LESSONS, book, NOW + DAY + 1).get(0);
        assertEquals(0, retry.level());
        assertNotEquals("shopping", retry.scene());
        reloaded.record(retry, turn("pass", "price", "多少钱"), NOW + DAY + 2);
        assertEquals(0, reloaded.choices("", LESSONS, book, NOW + DAY + 2).get(1).level());
        assertTrue(reloaded.choices("", LESSONS, book, NOW + DAY + RETRY + 1).get(0)
                .goal().startsWith("Recall · "));
    }

    @Test
    void savesOnlyConfirmedAssessmentsAndVettedPhrases() throws IOException {
        TutorPlan plan = TutorPlan.load(file);
        var market = plan.choices("", LESSONS, book, NOW).get(1);
        plan.record(market, turn("start", "price", ""), NOW);
        plan.record(market, turn("unclear", "price", "多少钱"), NOW);
        plan.record(market, turn("pass", "unrecognised", "多少钱"), NOW);
        assertFalse(Files.exists(file));
        plan.record(market, turn("retry", "price", "张伟的住址"), NOW);
        assertEquals("多少钱", TutorPlan.load(file).choices("", LESSONS, book, NOW).get(0).review());
        String json = Files.readString(file);
        assertFalse(json.contains("张伟的住址"));
        assertFalse(json.contains("多少钱"));
        assertFalse(json.contains("private answer"));
        assertFalse(json.contains("raw coaching note"));
        assertFalse(json.contains("想想水果的价格"));
    }

    @Test
    void studyingAnotherPhraseDoesNotEraseAnEarlierMistakeInTheSameSkill() {
        TutorPlan plan = TutorPlan.load(file);
        var market = plan.choices("", LESSONS, book, NOW).get(1);
        plan.record(market, turn("retry", "price", "太贵了"), NOW);
        plan.record(market, turn("pass", "price", "多少钱"), NOW + 100);
        TutorPlan next = TutorPlan.load(file);
        var due = next.choices("", LESSONS, book, NOW + RETRY).get(0);
        assertEquals("太贵了", due.review());
        next.record(due, turn("pass", "price", "多少钱"), NOW + RETRY);
        assertEquals("太贵了", TutorPlan.load(file).choices("", LESSONS, book, NOW + RETRY).get(0).review());
        next.record(due, turn("pass", "price", "太贵了"), NOW + RETRY + 1);
        assertEquals("多少钱", TutorPlan.load(file).choices("", LESSONS, book, NOW + DAY + 100).get(0).review());
    }

    @Test
    void aGeneralMistakeCanBecomeASpecificPracticeTarget() {
        TutorPlan plan = TutorPlan.load(file);
        var market = plan.choices("", LESSONS, book, NOW).get(1);
        plan.record(market, turn("retry", "price", ""), NOW);
        var due = plan.choices("", LESSONS, book, NOW + RETRY).get(0);
        plan.record(due, turn("pass", "price", "多少钱"), NOW + RETRY);
        assertEquals("Today 1/3 unaided · 0 to review", TutorPlan.load(file).summary(NOW + RETRY));
    }

    @Test
    void usingHelpKeepsThePhraseDueSoonAndDoesNotAdvanceTheDailyGoal() {
        TutorPlan plan = TutorPlan.load(file);
        var market = plan.choices("", LESSONS, book, NOW).get(1);
        plan.record(market, turn("pass", "price", "多少钱"), NOW, TutorPlan.Support.HELP);
        assertEquals("Today 0/3 unaided · 0 to review", plan.summary(NOW));
        TutorPlan next = TutorPlan.load(file);
        assertEquals("多少钱", next.choices("", LESSONS, book, NOW + RETRY).get(0).review());
        assertEquals("Today 0/3 unaided · 1 to review", next.summary(NOW + RETRY));
        next.record(market, turn("pass", "price", "多少钱"), NOW + RETRY, TutorPlan.Support.NONE);
        assertEquals("Today 1/3 unaided · 0 to review", next.summary(NOW + RETRY));
    }

    @Test
    void automaticReadingHintsFadeWithoutCountingAsUnaidedAndExtraHelpPreservesLevel() {
        TutorPlan plan = TutorPlan.load(file);
        var market = plan.choices("", LESSONS, book, NOW).get(1);
        var answer = turn("pass", "price", "多少钱");
        plan.record(market, answer, NOW, TutorPlan.Support.AUTO);
        assertEquals(1, plan.choices("", LESSONS, book, NOW).get(1).level());
        assertEquals("Today 0/3 unaided · 0 to review", plan.summary(NOW));
        plan.record(market, answer, NOW + DAY, TutorPlan.Support.AUTO);
        long due = NOW + 4 * DAY;
        assertEquals(2, plan.choices("", LESSONS, book, due).get(1).level());
        plan.record(market, answer, due, TutorPlan.Support.HELP);
        TutorPlan saved = TutorPlan.load(file);
        assertEquals(2, saved.choices("", LESSONS, book, due).get(1).level());
        assertEquals("Today 0/3 unaided · 1 to review", saved.summary(due + RETRY));
    }

    @Test
    void advancesEveryThreeQualifyingRepliesIndependentlyOfDailyAndSpacedReviewCounts() {
        var plan = TutorPlan.load(file);
        assertTrue(plan.automaticLanguage());
        assertEquals(TutorLanguage.ENGLISH, plan.language());
        var market = plan.choices("", LESSONS, book, NOW).get(1);
        var answer = turn("pass", "price", "多少钱");
        plan.record(market, answer, NOW, TutorPlan.Support.AUTO);
        plan.record(market, answer, NOW, TutorPlan.Support.AUTO);
        plan.record(market, answer, NOW, TutorPlan.Support.HELP);
        plan.record(market, turn("unclear", "price", ""), NOW);
        plan = TutorPlan.load(file);
        assertEquals(TutorLanguage.ENGLISH, plan.language());
        plan.record(market, answer, NOW, TutorPlan.Support.AUTO);
        assertEquals(TutorLanguage.BILINGUAL, plan.language());
        assertEquals("Today 0/3 unaided · 0 to review", plan.summary(NOW));

        for (var stage : List.of(TutorLanguage.CHINESE_FIRST, TutorLanguage.CHINESE_ONLY, TutorLanguage.CHINESE_ONLY)) {
            for (int i = 0; i < 3; i++) {
                plan.record(market, answer, NOW);
            }
            plan = TutorPlan.load(file);
            assertEquals(stage, plan.language());
        }
        assertEquals("Today 3/3 unaided · 0 to review", plan.summary(NOW));
        assertEquals(1, plan.choices("", LESSONS, book, NOW).get(1).level());
    }

    @Test
    void restoresSupportAfterTwoRetriesAndCanProgressAgainBeforeTheDrillIsDue() {
        var plan = TutorPlan.load(file);
        var market = plan.choices("", LESSONS, book, NOW).get(1);
        var answer = turn("pass", "price", "多少钱");
        var retry = turn("retry", "price", "多少钱");
        for (int i = 0; i < 6; i++) {
            plan.record(market, answer, NOW);
        }
        plan.record(market, retry, NOW);
        plan.record(market, answer, NOW, TutorPlan.Support.HELP);
        plan = TutorPlan.load(file);
        assertEquals(TutorLanguage.CHINESE_FIRST, plan.language());
        plan.record(market, retry, NOW, TutorPlan.Support.HELP);
        assertEquals(TutorLanguage.BILINGUAL, plan.language());
        for (int i = 0; i < 3; i++) {
            plan.record(market, answer, NOW, TutorPlan.Support.AUTO);
        }
        assertEquals(TutorLanguage.CHINESE_FIRST, plan.language());
    }

    @Test
    void fixedLanguagesPersistAndPauseOnlyTheAutomaticCourse() {
        var plan = TutorPlan.load(file);
        var market = plan.choices("", LESSONS, book, NOW).get(1);
        var answer = turn("pass", "price", "多少钱");
        plan.record(market, answer, NOW);
        plan.record(market, answer, NOW);
        for (var language : List.of(TutorLanguage.ENGLISH, TutorLanguage.BILINGUAL,
                TutorLanguage.CHINESE_FIRST, TutorLanguage.CHINESE_ONLY)) {
            plan.cycleLanguage();
            plan = TutorPlan.load(file);
            assertFalse(plan.automaticLanguage());
            assertEquals(language, plan.language());
            plan.record(market, answer, NOW);
        }
        plan.record(market, turn("retry", "price", "多少钱"), NOW);
        plan.cycleLanguage();
        plan = TutorPlan.load(file);
        assertTrue(plan.automaticLanguage());
        assertEquals(TutorLanguage.ENGLISH, plan.language());
        assertEquals("Today 3/3 unaided · 1 to review", plan.summary(NOW));
        plan.record(market, answer, NOW + DAY);
        assertEquals(TutorLanguage.BILINGUAL, plan.language());
    }

    @Test
    void upgradesOldDrillsOnlyWhenTheLearnerMakesAChange() throws IOException {
        String old = """
                {"version":1,"day":0,"passes":2,"drills":{"price/多少钱":{
                "skill":"PRICE","step":2,"due":0,"retry":false,"mistakes":1,"scene":"market","phrase":"多少钱"}}}
                """;
        Files.writeString(file, old);
        var plan = TutorPlan.load(file);
        assertNull(plan.error());
        assertTrue(plan.automaticLanguage());
        assertEquals(TutorLanguage.ENGLISH, plan.language());
        assertEquals(old, Files.readString(file));
        plan.cycleLanguage();
        plan = TutorPlan.load(file);
        assertEquals(2, plan.choices("", LESSONS, book, NOW).get(1).level());
        assertEquals("多少钱", plan.choices("", LESSONS, book, NOW).get(0).review());
    }

    @Test
    void preservesAnUnreadableSaveWhileTrackingProgressForTheSession() throws IOException {
        String invalidCourse = """
                {"version":2,"drills":{},"mode":"AUTO","course":{"stage":"ENGLISH","earned":3,"retry":false}}
                """;
        for (String original : List.of("{\"version\":99,\"future\":true}", invalidCourse)) {
            Files.writeString(file, original);
            TutorPlan plan = TutorPlan.load(file);
            assertNotNull(plan.error());
            plan.cycleLanguage();
            var market = plan.choices("", LESSONS, book, NOW).get(1);
            plan.record(market, turn("pass", "price", "多少钱"), NOW);
            assertTrue(plan.summary(NOW).startsWith("Today 1/3"));
            assertEquals(original, Files.readString(file));
        }
    }

    private static TutorBridge.Turn turn(String result, String focus, String phrase) {
        return new TutorBridge.Turn("下一题", "xià yī tí", "Next question", "raw coaching note",
                "private answer", result, focus, phrase, false, "想想水果的价格");
    }
}
