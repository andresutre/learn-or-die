package dev.everyday.mandarin;

import org.junit.jupiter.api.Test;

import java.util.EnumMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorldPaceTest {
    private static final int GAP = 45;
    private static final int SECOND = 20;

    @Test
    void usesTheSelectedGapAndPrefersARecentActionToGazeOrWalking() {
        for (int gap : new int[]{20, GAP, 90}) {
            WorldPace pace = new WorldPace();
            assertEquals(WorldEvent.RAIN, pace.tick(WorldEvent.RAIN, false, true, false, gap));
            quiet(pace, gap * SECOND - 3, true, gap);
            assertNull(pace.tick(WorldEvent.HARVEST, false, true, true, gap));
            assertNull(pace.tick(WorldEvent.FARM, false, true, true, gap));
            assertEquals(WorldEvent.HARVEST, pace.tick(WorldEvent.WALK, false, true, true, gap));
        }
    }

    @Test
    void stationaryActionsAndTransitionsAreEligibleAndWalkingRequiresTravel() {
        WorldPace pace = new WorldPace();
        for (WorldEvent event : new WorldEvent[]{WorldEvent.FARM, WorldEvent.EAT, WorldEvent.RAIN, WorldEvent.DUSK}) {
            assertEquals(event, observe(pace, event));
            pace.reset();
        }
        assertNull(pace.tick(WorldEvent.WALK, false, true, true, GAP));
        quiet(pace, 3 * 60 * SECOND, true, GAP);
        assertNull(observe(pace, WorldEvent.WALK));
        assertEquals(WorldEvent.WALK, pace.tick(WorldEvent.WALK, false, true, true, GAP));
        quiet(pace, 60 * SECOND, true, GAP);
        assertNull(pace.tick(WorldEvent.WALK, false, true, true, GAP));
    }

    @Test
    void playsTradeAndKitchenObservationsOnClosingTheScreen() {
        for (WorldEvent event : new WorldEvent[]{WorldEvent.TRADE, WorldEvent.KITCHEN, WorldEvent.FURNITURE}) {
            WorldPace pace = new WorldPace();
            assertNull(pace.tick(event, false, false, false, GAP));
            quiet(pace, 30 * SECOND, false, GAP);
            assertEquals(event, observe(pace, null));
            assertNull(observe(pace, null));
        }
    }

    @Test
    void dropsStaleObservationsAndWorldEventsSeenBehindScreens() {
        WorldPace pace = new WorldPace();
        assertNull(pace.tick(WorldEvent.TRADE, false, false, false, GAP));
        quiet(pace, 60 * SECOND, false, GAP);
        assertNull(observe(pace, null));
        assertNull(pace.tick(WorldEvent.EAT, false, false, false, GAP));
        assertNull(observe(pace, null));

        assertEquals(WorldEvent.FARM, observe(pace, WorldEvent.FARM));
        assertNull(pace.tick(WorldEvent.KITCHEN, false, false, false, GAP));
        assertNull(observe(pace, null));
        quiet(pace, GAP * SECOND, true, GAP);
        assertEquals(WorldEvent.EAT, observe(pace, WorldEvent.EAT));

        quiet(pace, GAP * SECOND - 2, true, GAP);
        assertNull(observe(pace, WorldEvent.HARVEST));
        assertNull(pace.tick(null, false, false, false, GAP));
        assertNull(observe(pace, null));
    }

    @Test
    void dangerClearsPendingObservationsAndRestartsTheQuietPeriod() {
        WorldPace pace = new WorldPace();
        assertNull(pace.tick(WorldEvent.TRADE, false, false, false, GAP));
        assertNull(pace.tick(WorldEvent.HARVEST, true, true, true, GAP));
        quiet(pace, 7 * SECOND, true, GAP);
        assertNull(pace.tick(WorldEvent.RAIN, true, true, false, GAP));
        quiet(pace, 8 * SECOND - 1, true, GAP);
        assertNull(pace.tick(WorldEvent.KITCHEN, false, false, false, GAP));
        assertNull(observe(pace, null));
        assertEquals(WorldEvent.EAT, observe(pace, WorldEvent.EAT));
    }

    @Test
    void dismissCancelsTheObservationAndResetClearsCooldowns() {
        WorldPace pace = new WorldPace();
        assertEquals(WorldEvent.VILLAGER, observe(pace, WorldEvent.VILLAGER));
        assertNull(pace.tick(WorldEvent.TRADE, false, false, false, GAP));
        quiet(pace, GAP * SECOND - 2, false, GAP);
        pace.dismiss();
        assertNull(observe(pace, null));
        assertNull(observe(pace, WorldEvent.VILLAGER));
        assertEquals(WorldEvent.EAT, observe(pace, WorldEvent.EAT));
        pace.reset();
        assertEquals(WorldEvent.VILLAGER, observe(pace, WorldEvent.VILLAGER));
    }

    @Test
    void wakeVariantsShareACooldownAndWakeAndVillagerCanRecur() {
        WorldPace pace = new WorldPace();
        assertEquals(WorldEvent.WAKE_CLEAR, observe(pace, WorldEvent.WAKE_CLEAR));
        quiet(pace, 180 * SECOND - 2, true, GAP);
        assertNull(observe(pace, WorldEvent.WAKE_RAIN));
        assertEquals(WorldEvent.WAKE_RAIN, observe(pace, WorldEvent.WAKE_RAIN));
        quiet(pace, GAP * SECOND - 1, true, GAP);
        assertEquals(WorldEvent.VILLAGER, observe(pace, WorldEvent.VILLAGER));
        quiet(pace, 120 * SECOND - 2, true, GAP);
        assertNull(observe(pace, WorldEvent.VILLAGER));
        assertEquals(WorldEvent.VILLAGER, observe(pace, WorldEvent.VILLAGER));
    }

    @Test
    void maintainsSpacingAndVarietyAcrossTwentyMinutesOfSwitchingActivity() {
        WorldPace pace = new WorldPace();
        WorldEvent[] observations = WorldEvent.values();
        EnumMap<WorldEvent, Integer> lastByEvent = new EnumMap<>(WorldEvent.class);
        int lastDanger = -1000;
        int lastPrompt = -1000;
        int prompts = 0;
        for (int tick = 0; tick < 20 * 60 * SECOND; tick++) {
            boolean danger = tick % 1700 < 70;
            boolean available = tick % 521 >= 100;
            boolean active = tick % 97 >= 50;
            WorldEvent event = tick % 11 == 0 ? observations[tick / 11 % observations.length] : null;
            if (danger) {
                lastDanger = tick;
            }
            WorldEvent played = pace.tick(event, danger, available, active, GAP);
            if (played == null) {
                continue;
            }

            assertTrue(available);
            assertTrue(tick - lastDanger > 8 * SECOND);
            assertTrue(tick - lastPrompt >= GAP * SECOND);
            if (played == WorldEvent.WALK) {
                assertTrue(active);
            }
            Integer previous = lastByEvent.put(played, tick);
            assertTrue(previous == null || tick - previous >= 75 * SECOND);
            lastPrompt = tick;
            prompts++;
        }
        assertTrue(prompts >= 15);
        assertTrue(lastByEvent.size() >= 5);
    }

    private static WorldEvent observe(WorldPace pace, WorldEvent event) {
        return pace.tick(event, false, true, false, GAP);
    }

    private static void quiet(WorldPace pace, int ticks, boolean available, int gap) {
        for (int i = 0; i < ticks; i++) {
            assertNull(pace.tick(null, false, available, false, gap));
        }
    }
}
