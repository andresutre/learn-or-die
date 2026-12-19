package dev.everyday.mandarin;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ActionCaptionTest {
    private static final Lesson.Line LINE =
            new Lesson.Line("我在制作木板。", "Wǒ zài zhì zuò mù bǎn.", "I'm making planks.");

    private static int width(String text) {
        return text.length() * 6;
    }

    private static ActionCaption caption(TutorLanguage language) {
        return ActionCaption.of(LINE, "制作", language, ActionCaptionTest::width);
    }

    @Test
    void groupsEachReadingWithItsWordAndKeepsPunctuationNeutral() {
        var words = caption(TutorLanguage.BILINGUAL).words();
        assertEquals(List.of("我", "在", "制作", "木板", "。"),
                words.stream().map(ActionCaption.Word::hanzi).toList());
        assertEquals(List.of("Wǒ", "zài", "zhì zuò", "mù bǎn", "."),
                words.stream().map(ActionCaption.Word::pinyin).toList());
        assertEquals(4, words.stream().map(ActionCaption.Word::color).distinct().count());
        assertEquals(words.get(1).color(), words.get(4).color());
    }

    @Test
    void alignsWideReadingsWithTheirWordsAndSeparatesNeighbors() {
        var caption = caption(TutorLanguage.ENGLISH);
        int right = 0;
        for (var word : caption.words()) {
            int top = width(word.hanzi()) * 2;
            int bottom = width(word.pinyin());
            if ("。".equals(word.hanzi())) {
                assertTrue(word.pinyinX() + bottom <= caption.textWidth());
                break;
            }
            assertTrue(Math.min(word.hanziX(), word.pinyinX()) >= right);
            assertEquals(word.hanziX() + top / 2, word.pinyinX() + bottom / 2);
            right = Math.max(word.hanziX() + top, word.pinyinX() + bottom);
        }
    }

    @Test
    void immersionHidesFirstTheTranslationThenTheReadings() {
        for (TutorLanguage language : TutorLanguage.values()) {
            var caption = caption(language);
            boolean onlyHanzi = language == TutorLanguage.CHINESE_ONLY;
            boolean translation = language == TutorLanguage.ENGLISH || language == TutorLanguage.BILINGUAL;
            assertEquals(translation ? LINE.en() : "", caption.english());
            for (var word : caption.words()) {
                assertEquals(onlyHanzi, word.pinyin().isEmpty());
            }
        }
        assertTrue(caption(TutorLanguage.BILINGUAL).height() > caption(TutorLanguage.CHINESE_FIRST).height());
        assertTrue(caption(TutorLanguage.CHINESE_FIRST).height() > caption(TutorLanguage.CHINESE_ONLY).height());
    }
}
