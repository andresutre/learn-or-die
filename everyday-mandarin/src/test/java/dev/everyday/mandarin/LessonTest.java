package dev.everyday.mandarin;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LessonTest {
    private static final List<Lesson> LESSONS = Lesson.load();

    @Test
    void loadsCompleteScenesInMenuOrder() {
        assertEquals(List.of("market", "cafe", "directions", "farm", "kitchen", "animals", "furniture", "building"),
                LESSONS.stream().map(Lesson::id).toList());

        for (Lesson lesson : LESSONS) {
            assertText(lesson.title(), lesson.id() + " title");
            assertTrue(lesson.title().length() <= 20, lesson.title());
            assertText(lesson.practice(), lesson.id() + " speaking practice");
            assertLine(lesson.example(), lesson.id() + " speaking example");
            assertEquals(3, lesson.turns().size(), lesson.id());

            for (Lesson.Turn turn : lesson.turns()) {
                assertText(turn.goal(), lesson.id() + " turn goal");
                assertTrue(turn.goal().length() <= 42, turn.goal());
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
            cafe       | Take your lunch away.                            | 打包，谢谢您。           | To go, thank you.
            cafe       | Ask for no chili at all.                         | 请别放辣椒。             | Please leave out the chili.
            directions | Ask how to get to the subway station.           | 请问，地铁站怎么走？     | Excuse me, how do I get to the subway station?
            directions | Confirm a left turn at the intersection.        | 在路口往左拐，对吗？     | I turn left at the intersection, correct?
            directions | Find out how long the walk takes.                | 走路要多久？             | How long does it take to walk there?
            farm | Suggest growing tomatoes. | 种点西红柿吧。 | Let's grow some tomatoes.
            farm | Ask for three seedlings. | 三棵就够了。 | Three seedlings will do.
            farm | Offer to water them yourself. | 我来浇吧。 | I'll water them.
            kitchen | Suggest tomato and egg stir-fry. | 做个西红柿炒鸡蛋吧。 | Let's make tomato and egg stir-fry.
            kitchen | Ask your friend to crack two eggs. | 打两个吧。 | Crack two.
            kitchen | Offer to cut the tomatoes. | 我来切西红柿。 | I'll cut the tomatoes.
            animals | Agree and ask when to feed the cat. | 行，几点喂？ | Sure. What time should I feed the cat?
            animals | Ask how much cat food to give. | 喂多少猫粮？ | How much cat food should I give?
            animals | Confirm half a bowl and fresh water. | 半碗猫粮，再换水。 | Half a bowl of cat food, then fresh water.
            furniture | Ask to see a small dining table. | 我想看看小餐桌。 | I'd like to see a small dining table.
            furniture | Find out how wide the table is. | 这张多宽？ | How wide is this one?
            furniture | Say it fits and ask about home delivery. | 合适，能送到家吗？ | It fits. Can you deliver it to my home?
            building | Report a leaking kitchen tap. | 厨房的水龙头漏水。 | The kitchen tap is leaking.
            building | Say three in the afternoon works. | 下午三点我在家。 | I'll be home at three in the afternoon.
            building | Ask for a phone call on arrival. | 到了给我打个电话吧。 | Call me when you arrive.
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
        assertTrue(line.zh().codePointCount(0, line.zh().length()) < 20, context + ": " + line.zh());
        assertText(line.py(), context + " pinyin");
        assertText(line.en(), context + " English");
    }

    private static void assertText(String value, String field) {
        assertTrue(value != null && !value.isBlank(), field + " must contain text");
    }
}
