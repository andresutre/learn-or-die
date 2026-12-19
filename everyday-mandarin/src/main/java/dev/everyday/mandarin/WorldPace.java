package dev.everyday.mandarin;

import java.util.EnumMap;

final class WorldPace {
    private static final int TICKS_PER_SECOND = 20;
    private static final int DANGER_QUIET_TICKS = 8 * TICKS_PER_SECOND;
    private static final int FRESH_TICKS = 3 * TICKS_PER_SECOND;
    private static final int SCREEN_WAIT_TICKS = 60 * TICKS_PER_SECOND;
    private static final int WALK_QUIET_TICKS = 10 * TICKS_PER_SECOND;

    private record Pending(WorldEvent event, long expiresAt, boolean awaitingScreenClose) {}

    private final EnumMap<WorldEvent, Long> lastByEvent = new EnumMap<>(WorldEvent.class);
    private long now;
    private long lastPlayed;
    private long quietThrough;
    private Pending pending;

    WorldEvent tick(WorldEvent event, boolean danger, boolean available, boolean active, int gapSeconds) {
        now++;
        if (danger) {
            quietThrough = now + DANGER_QUIET_TICKS;
            dismiss();
        }
        if (now <= quietThrough) {
            return null;
        }

        if (pending != null && now > pending.expiresAt()) {
            dismiss();
        }
        if (!available) {
            if (pending != null && !pending.awaitingScreenClose()) {
                dismiss();
            }
            if (isScreenEvent(event) && ready(event)) {
                remember(event, now + SCREEN_WAIT_TICKS, true);
            }
            return null;
        }

        if (pending != null && pending.awaitingScreenClose()) {
            pending = new Pending(pending.event(), now + FRESH_TICKS, false);
        }
        long gap = Math.max(1, gapSeconds) * (long) TICKS_PER_SECOND;
        long nextPrompt = lastPlayed == 0 ? now : lastPlayed + gap;
        if (event != null && event != WorldEvent.WALK && nextPrompt <= now + FRESH_TICKS && ready(event)) {
            remember(event, now + FRESH_TICKS, false);
        }
        if (now < nextPrompt) {
            return null;
        }
        if (pending != null) {
            return play(pending.event());
        }
        if (event == WorldEvent.WALK && active && now >= lastPlayed + gap + WALK_QUIET_TICKS && ready(event)) {
            return play(event);
        }
        return null;
    }

    void reset() {
        dismiss();
        now = 0;
        lastPlayed = 0;
        quietThrough = 0;
        lastByEvent.clear();
    }

    void dismiss() {
        pending = null;
    }

    private void remember(WorldEvent event, long expiresAt, boolean awaitingScreenClose) {
        if (pending == null || priority(event) >= priority(pending.event())) {
            pending = new Pending(event, expiresAt, awaitingScreenClose);
        }
    }

    private WorldEvent play(WorldEvent event) {
        dismiss();
        lastPlayed = now;
        lastByEvent.put(cooldownKey(event), now);
        return event;
    }

    private boolean ready(WorldEvent event) {
        Long last = lastByEvent.get(cooldownKey(event));
        return last == null || now - last >= cooldownSeconds(event) * TICKS_PER_SECOND;
    }

    private static boolean isScreenEvent(WorldEvent event) {
        return event == WorldEvent.TRADE || event == WorldEvent.KITCHEN || event == WorldEvent.FURNITURE;
    }

    private static WorldEvent cooldownKey(WorldEvent event) {
        return event == WorldEvent.WAKE_RAIN ? WorldEvent.WAKE_CLEAR : event;
    }

    private static int cooldownSeconds(WorldEvent event) {
        return switch (event) {
            case WAKE_CLEAR, WAKE_RAIN -> 180;
            case WALK -> 150;
            case VILLAGER, HUNGRY -> 120;
            case TRADE, KITCHEN -> 90;
            default -> 75;
        };
    }

    private static int priority(WorldEvent event) {
        return switch (event) {
            case TRADE, EAT, HARVEST, KITCHEN -> 3;
            case WAKE_CLEAR, WAKE_RAIN, VILLAGER -> 2;
            default -> 1;
        };
    }
}
