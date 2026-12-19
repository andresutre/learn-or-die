package dev.everyday.mandarin;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static dev.everyday.mandarin.PracticeLog.Skill.LISTEN;
import static dev.everyday.mandarin.PracticeLog.Skill.READ;
import static dev.everyday.mandarin.WorldEvent.HARVEST;
import static dev.everyday.mandarin.WorldEvent.TRADE;
import static dev.everyday.mandarin.WorldEvent.WALK;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorldDeckTest {
    private static final long NOW = 1_800_000_000_000L;
    private static final long DAY = Duration.ofDays(1).toMillis();
    private static final WorldCard TRADE_QUANTITY = card("trade_quantity", TRADE, "quantity", 0);
    private static final WorldCard TRADE_PRICE = card("trade_price", TRADE, "price", 0);
    private static final WorldCard TRADE_ADVANCED = card("trade_advanced", TRADE, "requests", 1);
    private static final WorldCard HARVEST_QUANTITY = card("harvest_quantity", HARVEST, "quantity", 0);
    private static final WorldCard HARVEST_TIME = card("harvest_time", HARVEST, "time", 0);
    private static final WorldCard HARVEST_ADVANCED = card("harvest_advanced", HARVEST, "description", 1);

    @TempDir
    Path directory;

    @Test
    void showsBothBeginnerPromptsBeforeRepeatingAndKeepsEventsSeparate() {
        PracticeLog log = PracticeLog.load(file());
        WorldDeck deck = deck(log);

        WorldCard first = deck.next(TRADE, NOW);
        WorldCard harvest = deck.next(HARVEST, NOW);
        WorldCard second = deck.next(TRADE, NOW);
        assertNotEquals(first, second);
        assertEquals(Set.of(TRADE_QUANTITY, TRADE_PRICE), Set.of(first, second));
        assertNotEquals(harvest, deck.next(HARVEST, NOW));
        assertEquals(first, deck.next(TRADE, NOW));
        assertEquals(new PracticeLog.Totals(0, 0, 0), log.totals(LISTEN));
        assertNull(deck.next(WALK, NOW));
    }

    @Test
    void advancesAfterIndependentSuccessOnBothBeginnerPrompts() {
        PracticeLog log = PracticeLog.load(file());
        record(log, TRADE_QUANTITY, true, false);
        record(log, TRADE_QUANTITY, true, false);
        record(log, TRADE_PRICE, true, true);
        WorldDeck deck = deck(log);

        assertEquals(TRADE_PRICE, deck.next(TRADE, NOW));
        assertEquals(TRADE_QUANTITY, deck.next(TRADE, NOW));
        record(log, TRADE_PRICE, true, false);

        assertEquals(TRADE_ADVANCED, deck.next(TRADE, NOW));
        assertEquals(0, deck.next(HARVEST, NOW).level());
    }

    @Test
    void startsWithAnUnseenPromptUntilTheSuccessfulCardIsDue() {
        PracticeLog log = PracticeLog.load(file());
        record(log, TRADE_QUANTITY, true, false);

        assertEquals(List.of(), deck(log).weakSkills(NOW));
        assertEquals(TRADE_PRICE, deck(log).next(TRADE, NOW + DAY - 1));
        assertEquals(TRADE_QUANTITY, deck(log).next(TRADE, NOW + DAY));
        assertEquals(HARVEST_QUANTITY, deck(log).next(HARVEST, NOW + DAY));
    }

    @Test
    void actionMistakesInformTheTutorWithoutAddingUnrelatedAmbientQuestions() {
        PracticeLog log = PracticeLog.load(file());
        WorldCard chop = ActionLesson.find("chop").question();
        log.record(LISTEN, "world." + chop.id(), false, false, NOW);
        WorldDeck deck = new WorldDeck(List.of(), log, new Random(0));
        assertEquals(List.of(chop.skill()), deck.weakSkills(NOW + DAY));
        assertNull(deck.next(chop.event(), NOW + DAY));
    }

    @Test
    void transfersAMissedSkillAndRetriesTheOriginalPromptAfterRestart() {
        PracticeLog log = PracticeLog.load(file());
        WorldDeck deck = deck(log);
        record(log, TRADE_QUANTITY, false, false);

        assertEquals(List.of("quantity"), deck.weakSkills(NOW));
        assertEquals(HARVEST_QUANTITY, deck.next(HARVEST, NOW));
        assertEquals(TRADE_QUANTITY, deck.next(TRADE, NOW));
        assertEquals(TRADE_PRICE, deck.next(TRADE, NOW));
        assertEquals(TRADE_QUANTITY, deck.next(TRADE, NOW));

        PracticeLog reloaded = PracticeLog.load(file());
        WorldDeck tomorrow = deck(reloaded);
        assertEquals(List.of("quantity"), tomorrow.weakSkills(NOW + DAY));
        assertEquals(TRADE_QUANTITY, tomorrow.next(TRADE, NOW + DAY));
        reloaded.record(LISTEN, id(TRADE_QUANTITY), true, false, NOW + DAY);
        assertEquals(List.of(), tomorrow.weakSkills(NOW + DAY));
    }

    @Test
    void exposesPerCardTotalsAndRetryStateWithoutChangingOtherSkills() {
        PracticeLog log = PracticeLog.load(file());
        String id = id(TRADE_QUANTITY);

        assertEquals(new PracticeLog.Totals(0, 0, 0), log.totals(LISTEN, id));
        assertFalse(log.needsPractice(LISTEN, id, NOW));
        log.record(READ, id, true, false, NOW);
        record(log, TRADE_QUANTITY, true, false);
        assertFalse(log.needsPractice(LISTEN, id, NOW + DAY - 1));
        assertTrue(log.needsPractice(LISTEN, id, NOW + DAY));
        record(log, TRADE_QUANTITY, true, true);

        PracticeLog reloaded = PracticeLog.load(file());
        assertTrue(reloaded.needsPractice(LISTEN, id, NOW));
        assertFalse(reloaded.needsPractice(READ, id, NOW + DAY));
        assertEquals(new PracticeLog.Totals(2, 1, 1), reloaded.totals(LISTEN, id));
        assertEquals(new PracticeLog.Totals(1, 1, 0), reloaded.totals(READ, id));
    }

    private Path file() {
        return directory.resolve("practice.tsv");
    }

    private static WorldDeck deck(PracticeLog log) {
        return new WorldDeck(List.of(TRADE_QUANTITY, TRADE_PRICE, TRADE_ADVANCED,
                HARVEST_QUANTITY, HARVEST_TIME, HARVEST_ADVANCED), log, new Random(7));
    }

    private static WorldCard card(String id, WorldEvent event, String skill, int level) {
        var prompt = new Lesson.Line("你要几个？", "Nǐ yào jǐ ge?", "How many do you want?");
        var answer = new Lesson.Line("我要两个。", "Wǒ yào liǎng ge.", "I want two.");
        var simpler = new Lesson.Line("几个？", "Jǐ ge?", "How many?");
        return new WorldCard(id, event, skill, level, prompt, answer, "我明天来。", simpler, "想想要见谁。");
    }

    private static void record(PracticeLog log, WorldCard card, boolean correct, boolean helped) {
        log.record(LISTEN, id(card), correct, helped, NOW);
    }

    private static String id(WorldCard card) {
        return "world." + card.id();
    }
}
