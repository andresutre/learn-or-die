package dev.everyday.mandarin;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class RecentWorldEventTest {
    @Test
    void keepsTheSpokenCardUntilAnotherEventOrExpiry() {
        RecentWorldEvent recent = new RecentWorldEvent();
        WorldCard card = WorldCard.load().stream().filter(c -> c.event() == WorldEvent.TRADE).findFirst().orElseThrow();
        recent.observe(WorldEvent.TRADE, 0);
        recent.rememberPrompt(card, 500);
        recent.observe(WorldEvent.WALK, 1_000);
        assertEquals(card, recent.promptAt(1_000));
        recent.observe(WorldEvent.TRADE, 1_200);
        assertEquals(card, recent.promptAt(1_200));
        recent.observe(WorldEvent.EAT, 2_000);
        recent.rememberPrompt(card, 2_001);
        assertNull(recent.promptAt(2_002));
        recent.observe(WorldEvent.TRADE, 5_000);
        recent.rememberPrompt(card, 6_000);
        assertNull(recent.promptAt(125_000));
    }

    @Test
    void everySensedEventCanBecomeTheRecentEvent() {
        RecentWorldEvent recent = new RecentWorldEvent();
        for (WorldEvent event : WorldEvent.values()) {
            recent.clear();
            recent.observe(event, 10_000);
            assertEquals(event, recent.eventAt(10_001));
        }
    }

    @Test
    void ambientEventsLeaveTimeToPracticeATrade() {
        RecentWorldEvent recent = new RecentWorldEvent();
        recent.observe(WorldEvent.TRADE, 10_000);
        recent.observe(WorldEvent.RAIN, 10_001);
        recent.observe(WorldEvent.WALK, 25_000);
        recent.observe(WorldEvent.BUILDING, 39_999);
        assertEquals(WorldEvent.TRADE, recent.eventAt(39_999));

        recent.observe(WorldEvent.WALK, 40_000);
        assertEquals(WorldEvent.WALK, recent.eventAt(40_001));
    }

    @Test
    void newMeaningfulEventsReplacePreviousOnesAndExpire() {
        RecentWorldEvent recent = new RecentWorldEvent();
        recent.observe(WorldEvent.WAKE_CLEAR, 0);
        recent.observe(WorldEvent.TRADE, 10_000);
        recent.observe(WorldEvent.HARVEST, 11_000);
        assertEquals(WorldEvent.HARVEST, recent.eventAt(130_999));
        assertNull(recent.eventAt(131_000));
    }

    @Test
    void clearingDiscardsTheEventAndItsPriority() {
        RecentWorldEvent recent = new RecentWorldEvent();
        recent.observe(WorldEvent.TRADE, 10_000);
        recent.clear();
        assertNull(recent.eventAt(10_001));
        recent.observe(WorldEvent.WALK, 10_002);
        assertEquals(WorldEvent.WALK, recent.eventAt(10_003));
    }
}
