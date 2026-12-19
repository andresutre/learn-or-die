package dev.everyday.mandarin;

import dev.everyday.mandarin.TutorBridge.Message;
import dev.everyday.mandarin.TutorBridge.Teaching;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TeachingChatTest {
    private static final Teaching EXAMPLE = new Teaching("Use 两 before 个.", "我要两个苹果。",
            "Wǒ yào liǎng ge píngguǒ.", "I want two apples.", "Try ordering two pears.");

    @Test
    void followUpsKeepTheSceneAndOnlyTheLastTwoCompleteExchanges() {
        var chat = new TeachingChat("你要几个？");
        assertNull(chat.latest());
        var initial = chat.history();
        chat.accept("How do I answer?", EXAMPLE);
        chat.accept("我要两个梨。", new Teaching("可以。", "我要两个梨。", "Wǒ yào liǎng ge lí.",
                "I want two pears.", "换成苹果试试。"));
        chat.accept("Why 两?", EXAMPLE);
        assertEquals(List.of(new Message("assistant", "你要几个？")), initial);
        assertEquals(List.of(new Message("assistant", "你要几个？"),
                new Message("user", "我要两个梨。"),
                new Message("assistant", "可以。 我要两个梨。 换成苹果试试。"),
                new Message("user", "Why 两?"),
                new Message("assistant", "Use 两 before 个. 我要两个苹果。 Try ordering two pears.")), chat.history());
        assertEquals(EXAMPLE, chat.latest());
    }

    @Test
    void chineseFirstExplainsInMandarinEvenAtTheBilingualRoleplayLevel() {
        assertEquals(0, TutorLanguage.ENGLISH.teachingLevel());
        assertEquals(1, TutorLanguage.BILINGUAL.teachingLevel());
        assertEquals(1, TutorLanguage.CHINESE_FIRST.level());
        assertEquals(2, TutorLanguage.CHINESE_FIRST.teachingLevel());
        assertEquals(2, TutorLanguage.CHINESE_ONLY.teachingLevel());
    }

    @Test
    void exampleSpeechFollowsTheLearnersLanguageMode() {
        var chat = new TeachingChat("你要几个？");
        chat.accept("How do I answer?", EXAMPLE);
        assertEquals(new TutorSpeech("我要两个苹果。", "I want two apples.", true), chat.example(TutorLanguage.ENGLISH));
        assertEquals(new TutorSpeech("我要两个苹果。", "I want two apples.", false), chat.example(TutorLanguage.BILINGUAL));
        assertEquals(new TutorSpeech("我要两个苹果。", "", false), chat.example(TutorLanguage.CHINESE_FIRST));
        assertEquals(new TutorSpeech("我要两个苹果。", "", false), chat.example(TutorLanguage.CHINESE_ONLY));
    }
}
