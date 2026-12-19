package dev.everyday.mandarin;

record TutorSpeech(String zh, String english, boolean englishFirst) {
    static TutorSpeech lesson(TutorLanguage language, String goal, TutorBridge.Turn turn) {
        String task = turn.result().equals("start") ? goal.replaceFirst("^(Review|Recall|Retry) · ", "") : "";
        String tip = turn.result().equals("retry") ? turn.note() : "";
        return compose(language, turn.zh(), turn.en(), task, tip);
    }

    static TutorSpeech offline(TutorLanguage language, LocalPractice practice) {
        return compose(language, practice.question().zh(), practice.question().en(), practice.englishGoal(), "");
    }

    private static TutorSpeech compose(TutorLanguage language, String zh, String translation,
                                       String task, String tip) {
        return switch (language) {
            case ENGLISH -> {
                String lead = task.isEmpty() ? tip : task + " Listen for this in Chinese.";
                String coaching = lead.isEmpty() || lead.codePoints().anyMatch(Character::isIdeographic)
                        || lead.length() + 1 + translation.length() > 280
                        ? translation : lead + " " + translation;
                yield new TutorSpeech(zh, coaching, true);
            }
            case BILINGUAL -> new TutorSpeech(zh, translation, false);
            case CHINESE_FIRST -> new TutorSpeech(zh, task, true);
            case CHINESE_ONLY -> new TutorSpeech(zh, "", false);
        };
    }
}
