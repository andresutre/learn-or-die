package dev.everyday.mandarin;

import java.time.Duration;

final class RecentWorldEvent {
    private static final long LIFETIME = Duration.ofMinutes(2).toMillis();
    private static final long PRIORITY_WINDOW = Duration.ofSeconds(30).toMillis();

    private record Seen(WorldEvent event, long time, WorldCard prompt, ActionLesson action) {}

    private Seen seen;

    void observe(WorldEvent event, long now) {
        if (event == null) return;
        WorldEvent current = eventAt(now);
        if (current != null && seen.action() != null && now - seen.time() < PRIORITY_WINDOW) return;
        if (current == null || now - seen.time() >= PRIORITY_WINDOW || priority(event) >= priority(current)) {
            seen = new Seen(event, now, current == event && seen.action() == null ? seen.prompt() : null, null);
        }
    }

    void rememberAction(ActionLesson action, long now) {
        WorldCard question = action.question();
        seen = new Seen(question.event(), now, question, action);
    }

    ActionLesson actionAt(long now) {
        return eventAt(now) == null ? null : seen.action();
    }

    void rememberPrompt(WorldCard prompt, long now) {
        if (eventAt(now) == prompt.event()) {
            seen = new Seen(seen.event(), seen.time(), prompt, null);
        }
    }

    WorldCard promptAt(long now) {
        return eventAt(now) == null ? null : seen.prompt();
    }

    WorldEvent eventAt(long now) {
        if (seen != null && now - seen.time() >= LIFETIME) {
            clear();
        }
        return seen == null ? null : seen.event();
    }

    void clear() {
        seen = null;
    }

    private static int priority(WorldEvent event) {
        return switch (event) {
            case TRADE, EAT, RIDE, HARVEST, KITCHEN, FURNITURE -> 2;
            case HUNGRY, FARM, ANIMALS, VILLAGER -> 1;
            case WAKE_CLEAR, WAKE_RAIN, RAIN, DUSK, BUILDING, WALK -> 0;
        };
    }
}
