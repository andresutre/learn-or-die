package dev.everyday.mandarin;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LessonTest {
    private static final List<Lesson> LESSONS = Lesson.load();

    @Test
    void loadsThreeCompleteScenes() {
        assertEquals(3, LESSONS.size());
        assertEquals(Set.of("market", "cafe", "directions"), Set.copyOf(LESSONS.stream().map(Lesson::id).toList()));

        for (Lesson lesson : LESSONS) {
            assertText(lesson.title(), lesson.id() + " title");
            assertText(lesson.practice(), lesson.id() + " speaking practice");
            assertLine(lesson.example(), lesson.id() + " speaking example");
            assertEquals(3, lesson.turns().size(), lesson.id());

            for (Lesson.Turn turn : lesson.turns()) {
                assertText(turn.goal(), lesson.id() + " turn goal");
                assertText(turn.tip(), turn.goal() + " tip");
                assertLine(turn.speaker(), turn.goal() + " speaker");

                List<Lesson.Line> choices = turn.choices();
                assertEquals(3, choices.size(), turn.goal());
                choices.forEach(choice -> assertLine(choice, turn.goal() + " choice"));
                assertEquals(3, choices.stream().map(Lesson.Line::zh).map(String::strip).distinct().count(), turn.goal());
                assertEquals(3, choices.stream().map(Lesson.Line::py).map(String::strip).distinct().count(), turn.goal());
                assertEquals(3, choices.stream().map(Lesson.Line::en).map(String::strip).distinct().count(), turn.goal());
            }
        }
    }

    @ParameterizedTest(name = "{0}: {1}")
    @CsvSource(delimiter = '|', textBlock = """
            market     | Find out the price of one apple.                | 苹果多少钱一个？         | How much is one apple?
            market     | Buy two apples.                                 | 我要两个。              | I'd like two.
            market     | Hand the seller the exact amount.               | 给您六块。              | Here's six yuan.
            cafe       | Order one serving of fried rice.                | 来一份炒饭。             | One serving of fried rice, please.
            cafe       | Take your lunch away.                            | 打包，谢谢。             | To go, thanks.
            cafe       | Ask for no chili at all.                         | 请别放辣椒。             | Please leave out the chili.
            directions | Ask how to get to the subway station.           | 请问，地铁站怎么走？     | Excuse me, how do I get to the subway station?
            directions | Check that you turn left at the intersection.   | 在路口往左拐，对吗？     | I turn left at the intersection, correct?
            directions | Find out how long the walk takes.                | 走路要多久？             | How long does it take to walk there?
            """)
    void marksTheReplyThatMatchesTheGoal(String scene, String goal, String mandarin, String meaning) {
        Lesson lesson = LESSONS.stream().filter(candidate -> candidate.id().equals(scene)).findFirst().orElseThrow();
        Lesson.Turn turn = lesson.turns().stream().filter(candidate -> candidate.goal().equals(goal))
                .findFirst().orElseThrow();
        assertTrue(turn.correct() >= 0 && turn.correct() < turn.choices().size(), "Correct choice must exist");
        Lesson.Line reply = turn.choices().get(turn.correct());
        assertEquals(mandarin, reply.zh());
        assertEquals(meaning, reply.en());
    }

    private static void assertLine(Lesson.Line line, String context) {
        assertText(line.zh(), context + " Mandarin");
        assertText(line.py(), context + " pinyin");
        assertText(line.en(), context + " English");
    }

    private static void assertText(String value, String field) {
        assertTrue(value != null && !value.isBlank(), field + " must contain text");
    }
}
