package dev.everyday.mandarin;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ActionLessonTest {
    @Test
    void everySupportedActionHasOneLesson() {
        var ids = Set.of("chop", "mine_stone", "mine_coal", "mine_iron", "mine_copper", "mine_diamond",
                "dig_dirt", "dig_sand", "dig_gravel", "dig_clay", "pick_flower", "harvest_wheat",
                "harvest_carrot", "harvest_potato", "plant", "place_torch", "place_table", "place_chest",
                "place_door", "place_bed", "place_wood", "place_stone", "place_glass", "place_block");
        assertEquals(ids.size(), ActionLesson.load().size());
        for (String id : ids) {
            var action = ActionLesson.find(id);
            assertNotNull(action, id);
            assertEquals(id, action.id());
        }
        assertNull(ActionLesson.find("unrecognized"));
    }

    @Test
    void captionsAlignTheVerbAndObjectWithTheirPinyin() {
        for (ActionLesson action : ActionLesson.load()) {
            var line = action.line();
            assertTrue(action.verb().matches("\\p{IsHan}+"), action.id());
            assertTrue(line.zh().matches("我在" + action.verb() + "\\p{IsHan}+。"), action.id());
            assertTrue(line.py().matches("Wǒ zài [\\p{IsLatin}]+( [\\p{IsLatin}]+)+\\."), line.py());
            assertEquals(line.zh().length() - 1, line.py().split(" ").length, line.zh());
            assertTrue(line.py().split(" ")[2].matches(".*[āáǎàēéěèīíǐìōóǒòūúǔùǖǘǚǜ].*"), line.py());
            assertTrue(line.en().matches("I'm [a-z]+ing .+\\."), line.en());
            assertFalse(action.tip().isBlank(), action.id());
        }
    }

    @Test
    void teachersGiveDifferentHintsForTheSameAction() {
        var phrases = new HashSet<String>();
        for (var action : ActionLesson.load()) {
            var word = action.example();
            assertTrue(phrases.add(word.zh()));
            assertTrue(word.zh().codePoints().anyMatch(c -> action.line().zh().indexOf(c) >= 0), word.zh());
            assertEquals(word.zh().length(), word.py().split(" ").length, word.zh());
            assertFalse(word.en().isBlank());
            assertEquals(action.tip(), Teacher.LIN.hint(action));
            assertTrue(Teacher.MEI.hint(action).contains(word.zh()));
            assertTrue(Teacher.MEI.hint(action).contains(word.en()));
        }
        assertEquals("砍价", ActionLesson.find("chop").example().zh());
    }

    @Test
    void eachFollowUpHasAnIndependentPracticeIdAndOneAcceptedReply() {
        var ids = new HashSet<String>();
        var skills = new HashSet<String>();
        for (WorldCard card : WorldCard.load()) {
            ids.add(card.id());
            skills.add(card.skill());
        }
        for (ActionLesson action : ActionLesson.load()) {
            var card = action.question();
            assertEquals("action_" + action.id(), card.id());
            assertTrue(ids.add(card.id()), card.id());
            assertNotNull(card.event(), card.id());
            assertTrue(skills.contains(card.skill()), card.id());
            assertEquals(0, card.level(), card.id());
            assertTrue(card.clue().matches(".*\\p{IsHan}.*"), card.id());
            assertTrue(card.other().matches(".*\\p{IsHan}.*"), card.id());
            for (var line : List.of(card.prompt(), card.answer(), card.simpler())) {
                assertTrue(line.zh().matches(".*\\p{IsHan}.*"), card.id());
                assertFalse(line.en().isBlank(), card.id());
                assertFalse(line.py().isBlank(), card.id());
            }
            assertTrue(card.simpler().zh().length() < card.prompt().zh().length(), card.id());
            var turn = new WorldTurn(card, true);
            assertTrue(turn.matches(card.answer().zh()), card.id());
            assertFalse(turn.matches(card.other()), card.id());
        }
    }
}
