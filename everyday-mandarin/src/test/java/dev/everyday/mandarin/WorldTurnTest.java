package dev.everyday.mandarin;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static dev.everyday.mandarin.PracticeLog.Skill.LISTEN;
import static dev.everyday.mandarin.PracticeLog.Skill.SPEAK;
import static org.junit.jupiter.api.Assertions.*;

class WorldTurnTest {
    @TempDir Path temp;

    @Test
    void everySituationHasVoicedThoughtsAndEnoughQuestionsToAdvance() {
        var ids = new HashSet<String>();
        var lessons = Lesson.load();
        for (WorldEvent event : WorldEvent.values()) {
            assertTrue(lessons.stream().anyMatch(lesson -> lesson.id().equals(event.scene())));
            assertTrue(WorldTurn.thoughts(event).size() >= 2);
            WorldTurn thought = new WorldTurn(event, WorldTurn.thoughts(event).get(0));
            assertFalse(thought.choicesVisible());
            assertFalse(thought.matches(""));
            var cards = WorldCard.load().stream().filter(c -> c.event() == event).toList();
            assertEquals(2, cards.stream().filter(c -> c.level() == 0).count(), event.name());
            assertEquals(1, cards.stream().filter(c -> c.level() == 1).count());
            for (var card : cards) {
                assertTrue(ids.add(card.id()));
                assertTrue(card.id().matches("[a-z][a-z0-9_]{1,55}"));
                assertTrue(Set.of("quantity", "ordering", "location", "time", "price", "requests",
                        "description", "directions").contains(card.skill()));
                assertNotEquals(card.prompt().zh(), card.simpler().zh());
                assertNotEquals(card.answer().zh(), card.other());
                for (var line : List.of(card.prompt(), card.simpler(), card.answer())) {
                    assertTrue(line.zh().matches(".*\\p{IsHan}.*"));
                    assertFalse(line.en().isBlank());
                    assertFalse(line.py().isBlank());
                }
            }
        }
        assertEquals(WorldCard.load().size(), ids.size());
    }

    @Test
    void actionsCanOnlyReplaceUnaidedObservations() {
        var thought = new WorldTurn(WorldEvent.WALK, WorldTurn.thoughts(WorldEvent.WALK).get(0));
        assertTrue(thought.canYieldToAction());
        thought.explain();
        assertFalse(thought.canYieldToAction());

        var prompt = question();
        assertFalse(prompt.canYieldToAction());
        while (!prompt.choicesVisible()) assertTrue(prompt.advance(true));
        assertFalse(prompt.canYieldToAction());
        var log = PracticeLog.load(temp.resolve("log"));
        prompt.answer(false, false, true, true, log, 1);
        assertFalse(prompt.canYieldToAction());
        while (!prompt.choicesVisible()) assertTrue(prompt.advance(true));
        prompt.answer(true, false, true, true, log, 2);
        assertFalse(prompt.canYieldToAction());
    }

    @Test
    void leavingOrIgnoringAnInvitationIsFreeAndNeverSavesAnything() {
        var log = PracticeLog.load(temp.resolve("log"));
        var turn = question();
        turn.answer(true, false, true, true, log, 1);
        assertFalse(turn.choicesVisible());
        for (int i = 0; i < 320; i++) turn.advance(true);
        assertEquals(0, turn.ticks());
        assertEquals(0, log.totals(LISTEN).attempts());
    }

    @Test
    void quietQuestionGetsOneWrittenRephraseAndKeepsItsDeadline() {
        var turn = question();
        for (int i = 0; i < 179; i++) assertTrue(turn.advance(true));
        assertEquals("", turn.displayDetail());
        for (int i = 179; i < 319; i++) {
            assertTrue(turn.advance(true));
            assertEquals(turn.card.clue(), turn.displayDetail());
            assertEquals(turn.card.prompt(), turn.line());
            assertTrue(turn.choicesVisible());
        }
        assertFalse(turn.advance(true));
    }

    @Test
    void onlyADisplayedClueCountsAsAssistance() {
        var log = PracticeLog.load(temp.resolve("log"));
        var guided = question();
        var independent = question();
        for (int i = 0; i < 180; i++) {
            guided.advance(true);
            independent.advance(true);
        }
        assertEquals(guided.card.clue(), guided.displayDetail());
        guided.answer(true, false, true, true, log, 1);
        assertEquals("", guided.displayDetail());
        assertEquals(new PracticeLog.Totals(1, 0, 1), log.totals(LISTEN));
        independent.answer(true, false, true, true, log, 2);
        assertEquals(new PracticeLog.Totals(2, 1, 1), log.totals(LISTEN));
    }

    @Test
    void noClueWithGuidanceOffOrDuringARetry() {
        var turn = question();
        for (int i = 0; i < 200; i++) turn.advance(false);
        assertEquals("", turn.displayDetail());
        turn.answer(false, false, true, true, PracticeLog.load(temp.resolve("log")), 1);
        for (int i = 0; i < 200; i++) turn.advance(true);
        assertEquals(turn.card.simpler(), turn.line());
        assertEquals("", turn.displayDetail());
    }

    @Test
    void manualHelpKeepsBothStepsBeforeAndAfterTheClue() {
        for (int wait : List.of(20, 180)) {
            var turn = question();
            for (int i = 0; i < wait; i++) turn.advance(true);
            assertEquals(wait == 180 ? turn.card.clue() : "", turn.displayDetail());
            turn.explain();
            for (int i = 0; i < 185; i++) turn.advance(true);
            assertEquals(turn.card.prompt().py(), turn.displayDetail());
            turn.explain();
            assertEquals(turn.card.prompt().en(), turn.displayDetail());
        }
    }

    @Test
    void aMissRephrasesAndModelsTheAnswerWithoutPenalizingTheRetry() {
        var log = PracticeLog.load(temp.resolve("log"));
        var turn = question();
        waitForChoices(turn);
        turn.answer(false, false, true, true, log, 1);
        assertEquals(WorldTurn.Stage.RETRY, turn.stage());
        assertEquals(turn.card.simpler(), turn.line());
        waitForChoices(turn);
        turn.answer(false, false, true, true, log, 2);
        assertEquals(turn.card.answer(), turn.line());
        assertEquals(WorldTurn.Stage.MODEL, turn.stage());
        assertEquals(new PracticeLog.Totals(1, 0, 0), log.totals(LISTEN));
        assertTrue(log.needsPractice(LISTEN, "world." + turn.card.id(), 3));
    }

    @Test
    void hintsAndMutedOrVisibleQuestionsDoNotEarnIndependentCredit() {
        var log = PracticeLog.load(temp.resolve("log"));
        var turn = question();
        turn.explain();
        assertEquals(WorldTurn.Help.PINYIN, turn.help());
        turn.explain();
        assertEquals(WorldTurn.Help.MEANING, turn.help());
        turn.answer(true, false, true, true, log, 1);
        for (int mode = 0; mode < 3; mode++) {
            var next = question();
            waitForChoices(next);
            next.answer(true, false, mode != 0, mode != 1, log, mode + 2);
        }
        assertEquals(new PracticeLog.Totals(4, 1, 3), log.totals(LISTEN));
    }

    @Test
    void voiceAcceptsOnlyTheModeledLineAndTreatsReadingItAsGuided() {
        var log = PracticeLog.load(temp.resolve("log"));
        var turn = question();
        waitForChoices(turn);
        String reply = turn.card.answer().zh();
        assertTrue(turn.matches(" " + reply.replace("。", " ") + "！"));
        assertFalse(turn.matches("不" + reply));
        assertFalse(turn.matches(turn.card.other()));
        assertFalse(turn.matches(""));
        turn.answer(true, true, true, true, log, 1);
        assertEquals(new PracticeLog.Totals(1, 0, 1), log.totals(SPEAK));
        assertEquals(WorldTurn.Stage.CORRECT, turn.stage());
        assertFalse(turn.choicesVisible());
    }

    private WorldTurn question() {
        return new WorldTurn(WorldCard.load().get(0), true);
    }

    private void waitForChoices(WorldTurn turn) {
        for (int i = 0; i < 45; i++) assertTrue(turn.advance(true));
        assertTrue(turn.choicesVisible());
    }
}
