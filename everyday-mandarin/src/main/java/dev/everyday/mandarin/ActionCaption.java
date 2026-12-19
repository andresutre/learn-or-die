package dev.everyday.mandarin;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

record ActionCaption(List<Word> words, String english, int textWidth, int englishWidth, int height) {
    record Word(String hanzi, String pinyin, int color, int hanziX, int pinyinX) {}

    private static final int SKY = 0xffc7e6f4;
    private static final int PAPER = 0xfffff8e9;
    private static final int AMBER = 0xffffcc83;
    private static final int LEAF = 0xffa5e2c1;

    static ActionCaption of(Lesson.Line line, String verb, TutorLanguage language, ToIntFunction<String> measure) {
        String zh = line.zh();
        int object = 2 + verb.length();
        String[] parts = {"我", "在", verb, zh.substring(object, zh.length() - 1)};
        int[] colors = {SKY, PAPER, AMBER, LEAF};
        List<String> sounds = List.of(line.py().substring(0, line.py().length() - 1).split(" "));
        boolean reading = language != TutorLanguage.CHINESE_ONLY;
        String english = language.englishTask() ? line.en() : "";
        List<Word> words = new ArrayList<>();
        int syllable = 0;
        int hanziEnd = 0;
        int pinyinEnd = 0;
        for (int i = 0; i < parts.length; i++) {
            String hanzi = parts[i];
            int end = syllable + hanzi.codePointCount(0, hanzi.length());
            String pinyin = reading ? String.join(" ", sounds.subList(syllable, end)) : "";
            syllable = end;

            int top = measure.applyAsInt(hanzi) * 2;
            int bottom = measure.applyAsInt(pinyin);
            int x = Math.max(hanziEnd, pinyinEnd);
            if (i > 0) x += reading ? 5 : 2;
            int hanziX = x + Math.max(0, bottom - top) / 2;
            int pinyinX = x + Math.max(0, top - bottom) / 2;
            words.add(new Word(hanzi, pinyin, colors[i], hanziX, pinyinX));
            hanziEnd = hanziX + top;
            pinyinEnd = pinyinX + bottom;
        }
        words.add(new Word("。", reading ? "." : "", PAPER, hanziEnd, pinyinEnd));
        int width = Math.max(hanziEnd + measure.applyAsInt("。"), pinyinEnd + measure.applyAsInt("."));
        int height = language.englishTask() ? 49 : reading ? 37 : 26;
        return new ActionCaption(List.copyOf(words), english, width, measure.applyAsInt(english), height);
    }
}
