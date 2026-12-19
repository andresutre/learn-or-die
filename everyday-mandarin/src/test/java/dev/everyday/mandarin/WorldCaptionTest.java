package dev.everyday.mandarin;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static dev.everyday.mandarin.TutorLanguage.*;
import static dev.everyday.mandarin.WorldCaption.Audio.*;
import static org.junit.jupiter.api.Assertions.*;

class WorldCaptionTest {
    private static final WorldCard CARD = ActionLesson.find("chop").question();
    private static final WorldCaption.Controls KEYS = new WorldCaption.Controls("F7", "M", "V", "Q", "Z");
    private final WorldTurn turn = new WorldTurn(CARD, false);

    private WorldCaption caption(TutorLanguage language) {
        return WorldCaption.of(turn, language, KEYS, "", LISTEN_FIRST, false);
    }

    private void waitForChoices() {
        while (!turn.choicesVisible()) assertTrue(turn.advance(true));
    }

    @Test
    void listeningDoesNotGiveAwayThePromptWhenChoicesAppear() {
        WorldCaption listening = caption(ENGLISH);
        assertEquals("听一听…", listening.line());
        assertNull(listening.left());
        assertEquals("M", listening.extra().key());
        waitForChoices();
        WorldCaption choosing = caption(ENGLISH);
        assertEquals("", choosing.line());
        assertEquals("", choosing.detail());
        assertEquals("F7", choosing.help().key());
        assertEquals("V", choosing.extra().key());
        assertEquals(new WorldCaption.Key("Q", CARD.other()), choosing.left());
        assertEquals(new WorldCaption.Key("Z", CARD.answer().zh()), choosing.right());
        turn.explain();
        assertEquals(CARD.prompt().zh(), caption(ENGLISH).line());
        assertEquals(CARD.prompt().py(), caption(ENGLISH).detail());
        assertEquals("Meaning", caption(ENGLISH).help().label());
        turn.explain();
        assertEquals(CARD.prompt().en(), caption(ENGLISH).detail());
    }

    @Test
    void quietPauseOffersASimplerPromptAndKeepsTheAnswerKeys() {
        for (int i = 0; i < 180; i++) assertTrue(turn.advance(true));
        var hint = caption(CHINESE_ONLY);
        assertEquals(CARD.simpler().zh(), hint.line());
        assertEquals(CARD.clue(), hint.detail());
        assertEquals(CARD.answer().zh(), hint.right().label());
        assertTrue(hint.translation().isEmpty());
    }

    @Test
    void mutedAndRecordingStatesDoNotAdvertiseUnavailableShortcuts() {
        waitForChoices();
        var keys = new WorldCaption.Controls("", "", "", "1", "2");
        var silent = WorldCaption.of(turn, ENGLISH, keys, "", MUTED, false);
        assertEquals(CARD.prompt().zh(), silent.line());
        assertNull(silent.help());
        assertNull(silent.extra());
        assertEquals("1", silent.left().key());
        var recording = WorldCaption.of(turn, ENGLISH, KEYS, "录音中", VOICED, false);
        assertNull(recording.help());
        assertNull(recording.extra());
        assertEquals("录音中", recording.heading());
        turn.explain();
        turn.explain();
        assertEquals("More time", WorldCaption.of(turn, ENGLISH, KEYS, "", MUTED, false).help().label());
    }

    @Test
    void feedbackRevealsOnlyTheRequestedSupportAndKeepsItDuringReplay(@TempDir Path temp) {
        waitForChoices();
        turn.answer(true, false, true, true, PracticeLog.load(temp.resolve("log")), 1);
        assertTrue(caption(ENGLISH).success());
        assertEquals("Replay", caption(ENGLISH).help().label());
        assertEquals(CARD.answer().en(), caption(BILINGUAL).translation());
        assertTrue(caption(CHINESE_FIRST).translation().isEmpty());
        assertEquals(CARD.answer().py(), caption(CHINESE_FIRST).detail());
        assertTrue(caption(CHINESE_ONLY).detail().isEmpty());
        turn.explain();
        assertEquals(CARD.answer().py(), caption(CHINESE_ONLY).detail());
        assertTrue(caption(CHINESE_ONLY).translation().isEmpty());
        assertEquals(CARD.answer().en(), caption(CHINESE_FIRST).translation());
        assertEquals(CARD.answer().en(), caption(ENGLISH).translation());
        turn.explain();
        for (var language : TutorLanguage.values()) {
            assertEquals(CARD.answer().py(), caption(language).detail());
            assertEquals(CARD.answer().en(), caption(language).translation());
        }
    }

    @Test
    void twoMissesShowAnExampleWithoutASuccessMark(@TempDir Path temp) {
        var log = PracticeLog.load(temp.resolve("log"));
        waitForChoices();
        turn.answer(false, false, true, true, log, 1);
        assertEquals("Try again", caption(ENGLISH).heading());
        waitForChoices();
        turn.answer(false, false, true, true, log, 2);
        var example = caption(ENGLISH);
        assertFalse(example.success());
        assertEquals("Example", example.heading());
        assertEquals(CARD.answer().zh(), example.line());
        assertEquals(CARD.answer().en(), example.translation());
        assertNull(example.left());
    }

    @Test
    void subtitleShiftClearsTheReticleAndHeldItemName() {
        for (int w : new int[]{320, 427, 640, 1280}) {
            for (int h : new int[]{240, 268, 360, 720}) {
                for (int panel : new int[]{68, 78, 88, 98}) {
                    for (boolean portrait : new boolean[]{true, false}) {
                        var pos = WorldHud.Position.fit(w, h, panel, portrait, true);
                        assertTrue(pos.x() >= 6);
                        assertTrue(pos.x() + pos.scale() * (portrait ? 256 : 192) <= w - 6);
                        assertTrue(pos.y() >= h / 2f + 7.99);
                        assertTrue(pos.y() + panel * pos.scale() <= h - 60);
                        if (portrait) assertTrue(pos.x() + 186 * pos.scale() >= w / 2f + 7.99);
                    }
                }
            }
        }
    }
}
