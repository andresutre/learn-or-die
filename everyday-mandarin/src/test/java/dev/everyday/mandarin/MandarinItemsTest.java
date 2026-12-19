package dev.everyday.mandarin;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class MandarinItemsTest {
    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            minecraft:apple | 苹果 | píngguǒ | 洗两个苹果。 | Xǐ liǎng ge píngguǒ.
            farmersdelight:tomato | 西红柿 | xīhóngshì | 切两个西红柿。 | Qiē liǎng ge xīhóngshì.
            farm_and_charm:tomato | 西红柿 | xīhóngshì | 挑两个西红柿。 | Tiāo liǎng ge xīhóngshì.
            expandeddelight:ground_salt | 盐 | yán | 放一小勺盐。 | Fàng yì xiǎo sháo yán.
            handcrafted:oak_chair | 木椅 | mùyǐ | 搬一把木椅。 | Bān yì bǎ mùyǐ.
            """)
    void looksUpMandarinAndPronunciationByItemId(
            String id, String zh, String py, String phrase, String phrasePy) {
        MandarinItems.Vocabulary word = MandarinItems.lookup(id);
        assertNotNull(word);
        assertEquals(zh, word.zh());
        assertEquals(py, word.py());
        assertEquals(phrase, word.phrase());
        assertEquals(phrasePy, word.phrasePy());
    }

    @Test
    void leavesUnlistedAndUnknownItemsUnlabeled() {
        assertNull(MandarinItems.lookup("minecraft:diamond"));
        assertNull(MandarinItems.lookup("another_mod:apple"));
        assertNull(MandarinItems.lookup("INVALID:apple"));
    }
}
