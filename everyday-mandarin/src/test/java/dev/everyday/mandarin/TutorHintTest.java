package dev.everyday.mandarin;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TutorHintTest {
    @Test
    void waitsForTwelveConsecutiveSecondsAndOnlyCountsDisplayedHelp() {
        TutorHint hint = new TutorHint("想想要买几个");
        waitTicks(hint, 239);
        assertEquals("", hint.show());
        hint.tick(false);
        waitTicks(hint, 239);
        assertEquals("", hint.show());
        hint.tick(true);
        assertFalse(hint.seen());
        assertEquals("想想要买几个", hint.show());
        assertTrue(hint.seen());
        hint.tick(true);
        assertEquals("想想要买几个", hint.show());
    }

    @Test
    void typingBeforeTheNextFrameLeavesTheReplyUnaided() {
        TutorHint hint = new TutorHint("想想要买几个");
        waitTicks(hint, 240);
        hint.interrupt();
        assertEquals("", hint.show());
        assertFalse(hint.seen());
    }

    @Test
    void aLegacyPromptGetsOneHintAndKeepsTheHelpRecordAfterItDisappears() {
        TutorHint hint = new TutorHint("");
        waitTicks(hint, 240);
        assertEquals("先说一两个词也可以。", hint.show());
        hint.tick(false);
        waitTicks(hint, 240);
        assertEquals("", hint.show());
        assertTrue(hint.seen());
    }

    private static void waitTicks(TutorHint hint, int ticks) {
        for (int i = 0; i < ticks; i++) hint.tick(true);
    }
}
