package dev.everyday.mandarin;

import dev.everyday.mandarin.TutorBridge.Message;
import dev.everyday.mandarin.TutorBridge.Teaching;
import java.util.ArrayList;
import java.util.List;

final class TeachingChat {
    private final List<Message> messages = new ArrayList<>();
    private Teaching latest;

    TeachingChat(String prompt) {
        messages.add(new Message("assistant", prompt));
    }

    List<Message> history() {
        return List.copyOf(messages);
    }

    void accept(String question, Teaching lesson) {
        latest = lesson;
        messages.add(new Message("user", question));
        messages.add(new Message("assistant", String.join(" ", lesson.explanation(), lesson.zh(), lesson.practice())));
        if (messages.size() > 5) messages.subList(1, 3).clear();
    }

    Teaching latest() {
        return latest;
    }

    TutorSpeech example(TutorLanguage language) {
        return new TutorSpeech(latest.zh(), language.englishTask() ? latest.en() : "",
                language == TutorLanguage.ENGLISH);
    }
}
