package dev.everyday.mandarin;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static dev.everyday.mandarin.PracticeLog.Skill.LISTEN;

final class WorldDeck {
    private enum Priority { REVIEW, NEW_WEAK_SKILL, NEW, EARLY_WEAK_SKILL, EARLY }

    private record Choice(WorldCard card, Priority priority) {}

    private final Map<WorldEvent, List<WorldCard>> byEvent = new EnumMap<>(WorldEvent.class);
    private final Map<WorldEvent, List<String>> shown = new EnumMap<>(WorldEvent.class);
    private final List<WorldCard> reviewCards;
    private final PracticeLog log;
    private final Random random;

    WorldDeck(List<WorldCard> cards, PracticeLog log, Random random) {
        reviewCards = new ArrayList<>(cards);
        for (ActionLesson action : ActionLesson.load()) reviewCards.add(action.question());
        this.log = log;
        this.random = random;
        for (WorldCard card : cards) {
            byEvent.computeIfAbsent(card.event(), event -> new ArrayList<>()).add(card);
        }
    }

    WorldCard next(WorldEvent event, long nowMillis) {
        List<WorldCard> eventCards = byEvent.getOrDefault(event, List.of());
        long masteredBeginners = eventCards.stream()
                .filter(card -> card.level() == 0 && totals(card).independent() > 0)
                .count();
        List<WorldCard> eligible = eventCards.stream()
                .filter(card -> card.level() == 0 || masteredBeginners >= 2)
                .toList();
        if (eligible.isEmpty()) {
            return null;
        }

        List<String> history = shown.computeIfAbsent(event, key -> new ArrayList<>());
        List<WorldCard> candidates = eligible.stream().filter(card -> !history.contains(card.id())).toList();
        if (candidates.isEmpty()) {
            String last = history.get(history.size() - 1);
            history.clear();
            candidates = eligible.size() == 1 ? eligible
                    : eligible.stream().filter(card -> !card.id().equals(last)).toList();
        }

        Map<String, Integer> weakSkills = reviewCounts(nowMillis);
        List<Choice> choices = new ArrayList<>();
        for (WorldCard card : candidates) {
            choices.add(new Choice(card, priority(card, weakSkills.containsKey(card.skill()), nowMillis)));
        }
        Collections.shuffle(choices, random);
        WorldCard card = choices.stream().min(Comparator.comparing(Choice::priority)).orElseThrow().card();
        history.add(card.id());
        return card;
    }

    List<String> weakSkills(long nowMillis) {
        return reviewCounts(nowMillis).entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .map(Map.Entry::getKey)
                .toList();
    }

    private Map<String, Integer> reviewCounts(long nowMillis) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (WorldCard card : reviewCards) {
            if (log.needsPractice(LISTEN, "world." + card.id(), nowMillis)) {
                counts.merge(card.skill(), 1, Integer::sum);
            }
        }
        return counts;
    }

    private Priority priority(WorldCard card, boolean weakSkill, long nowMillis) {
        if (log.needsPractice(LISTEN, "world." + card.id(), nowMillis)) {
            return Priority.REVIEW;
        }
        if (totals(card).attempts() == 0) {
            return weakSkill ? Priority.NEW_WEAK_SKILL : Priority.NEW;
        }
        return weakSkill ? Priority.EARLY_WEAK_SKILL : Priority.EARLY;
    }

    private PracticeLog.Totals totals(WorldCard card) {
        return log.totals(LISTEN, "world." + card.id());
    }
}
