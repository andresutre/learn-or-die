package dev.everyday.mandarin;

record WorldCaption(String heading, String line, String detail, String translation,
                    Key help, Key extra, Key left, Key right, boolean success) {
    enum Audio { MUTED, VOICED, LISTEN_FIRST }
    record Key(String key, String label) {
        static Key shortcut(String key, String label) {
            return key.isEmpty() ? null : new Key(key, label);
        }
    }
    record Controls(String help, String menu, String speak, String left, String right) {}

    static WorldCaption of(WorldTurn turn, TutorLanguage language, Controls keys, String status,
                           Audio audio) {
        boolean english = language.englishTask();
        boolean show = turn.choicesVisible();
        boolean correct = turn.stage() == WorldTurn.Stage.CORRECT;
        boolean feedback = correct || turn.stage() == WorldTurn.Stage.MODEL;
        String detail = turn.displayDetail();
        boolean helped = turn.help().manual();
        String heading = switch (turn.stage()) {
            case THOUGHT -> "";
            case QUESTION -> show ? (english ? "Your turn" : "轮到你") : turn.event.title();
            case RETRY -> english ? "Try again" : "再试一次";
            case CORRECT -> english ? "Well done" : "说得好";
            case MODEL -> english ? "Example" : "可以这样说";
        };
        boolean pinyin = feedback && (language != TutorLanguage.CHINESE_ONLY || helped);
        boolean meaning = feedback && (english || turn.help() == WorldTurn.Help.MEANING
                || language == TutorLanguage.CHINESE_FIRST && helped);
        String hint = english ? "Hint" : "提示";
        if (meaning || turn.help() == WorldTurn.Help.MEANING) {
            hint = audio == Audio.MUTED ? (english ? "More time" : "延长") : (english ? "Replay" : "重听");
        } else if (pinyin || helped) {
            hint = english ? "Meaning" : "释义";
        }
        Key help = Key.shortcut(keys.help(), hint);
        Key extra = null;
        if (turn.asking()) {
            extra = show && !keys.speak().isEmpty()
                    ? new Key(keys.speak(), english ? "Hold to speak" : "按住说")
                    : Key.shortcut(keys.menu(), english ? "Menu" : "菜单");
        }
        if (heading.isEmpty() || !status.isEmpty()) {
            heading = status;
            extra = help = null;
        }
        String line = turn.line().zh();
        String translation = "";
        if (turn.help() == WorldTurn.Help.HINT) {
            line = turn.card.simpler().zh();
        } else if (turn.asking() && !helped && audio == Audio.LISTEN_FIRST) {
            line = show ? "" : "听一听…";
        } else if (feedback) {
            if (pinyin) detail = turn.line().py();
            if (meaning) translation = turn.line().en();
        }
        Key left = null, right = null;
        if (show) {
            String answer = turn.card.answer().zh(), other = turn.card.other();
            left = new Key(keys.left(), turn.firstCorrect ? answer : other);
            right = new Key(keys.right(), turn.firstCorrect ? other : answer);
        }
        return new WorldCaption(heading, line, detail, translation, help, extra, left, right, correct);
    }
}
