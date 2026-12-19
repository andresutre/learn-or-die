package dev.everyday.mandarin;

import org.junit.jupiter.api.Test;

import static dev.everyday.mandarin.Immersion.Pace.*;
import static org.junit.jupiter.api.Assertions.*;

class ActionPaceTest {
    private final WorldPace pace = new WorldPace();

    private void waitTicks(int count) {
        for (int i = 0; i < count; i++) pace.tick(null, false, true, true, NORMAL.seconds);
    }

    @Test
    void variesTheActionSoonerThanRepeatingTheSameLine() {
        waitTicks(1);
        assertTrue(pace.narrate("chop", NORMAL));
        waitTicks(79);
        assertFalse(pace.narrate("mine_stone", NORMAL));
        waitTicks(1);
        assertTrue(pace.narrate("mine_stone", NORMAL));
        waitTicks(819);
        assertFalse(pace.narrate("chop", NORMAL));
        waitTicks(1);
        assertTrue(pace.narrate("chop", NORMAL));
        pace.reset();
        waitTicks(1);
        assertTrue(pace.narrate("chop", NORMAL));
    }

    @Test
    void dangerAndQuietModesApplyToCaptionsAndQuestions() {
        pace.tick(null, true, false, true, NORMAL.seconds);
        waitTicks(160);
        assertFalse(pace.narrate("plant", NORMAL));
        assertFalse(pace.followUp(NORMAL));
        waitTicks(1);
        assertFalse(pace.narrate("plant", OFF));
        assertFalse(pace.followUp(OFF));
        assertTrue(pace.narrate("plant", AMBIENT));
        assertFalse(pace.followUp(AMBIENT));
    }

    @Test
    void aQuestionReservesTheNextIntervalInBothDirections() {
        waitTicks(1);
        pace.asked(NORMAL);
        waitTicks(115);
        assertFalse(pace.followUp(NORMAL));
        waitTicks(785);
        assertTrue(pace.followUp(NORMAL));
        assertNull(visitVillager());
        waitTicks(899);
        assertEquals(WorldEvent.VILLAGER, visitVillager());
    }

    private WorldEvent visitVillager() {
        return pace.tick(WorldEvent.VILLAGER, false, true, true, NORMAL.seconds);
    }
}
