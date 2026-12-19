package dev.everyday.mandarin;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Map;

final class Immersion {
    record Situation(String name, List<String> goals, String challenge, Map<String, String> tasks) {}
    enum Setting {
        LISTEN("Listen first"), LABELS("Item names"), PINYIN("Item pinyin"), CUES("World audio"), VOICE("Tutor voice");
        final String label;
        Setting(String label) { this.label = label; }
    }

    private static final Map<String, Situation> SCENES = Lesson.read("situations",
            new TypeToken<Map<String, Situation>>() {}.getType());
    private static final Map<String, Lesson.Line> CUES = Lesson.read("everyday",
            new TypeToken<Map<String, Lesson.Line>>() {}.getType());
    private static final List<Integer> SPEAKERS = List.of(-1, 3, 5, 7);
    private static final Gson JSON = new Gson();
    private static final class Preferences {
        boolean listen = true;
        boolean labels = true;
        boolean pinyin;
        boolean cues = true;
        int speaker = -1;
    }

    private static Preferences prefs = new Preferences();
    private static Path file;
    private static PracticeLog practice;
    private static String error;
    private static boolean damaged;

    static void init() {
        Path config = FabricLoader.getInstance().getConfigDir();
        practice = PracticeLog.load(config.resolve("everyday-mandarin-practice.tsv"));
        file = config.resolve("everyday-mandarin-immersion.json");
        if (Files.notExists(file)) return;
        try {
            if (Files.size(file) > 4096) throw new IOException();
            Preferences loaded = JSON.fromJson(Files.readString(file), Preferences.class);
            if (loaded == null || !SPEAKERS.contains(loaded.speaker)) throw new IOException();
            prefs = loaded;
        } catch (IOException | JsonParseException | SecurityException ex) {
            damaged = true;
            error = "Can't read settings. Changes last for this session.";
        }
    }

    static void cycle(Setting key) {
        switch (key) {
            case LISTEN -> prefs.listen = !prefs.listen;
            case LABELS -> prefs.labels = !prefs.labels;
            case PINYIN -> prefs.pinyin = !prefs.pinyin;
            case CUES -> prefs.cues = !prefs.cues;
            case VOICE -> prefs.speaker = SPEAKERS.get((SPEAKERS.indexOf(prefs.speaker) + 1) % SPEAKERS.size());
        }
        if (damaged) return;
        try {
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, JSON.toJson(prefs));
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            error = null;
        } catch (IOException | SecurityException ex) {
            error = "Can't save settings. Changes last for this session.";
        }
    }

    static String label(Setting setting) {
        return setting.label + " · " + switch (setting) {
            case LISTEN -> enabled() ? "On" : "Off";
            case LABELS -> labels() ? "On" : "Off";
            case PINYIN -> pinyin() ? "On" : "Shift";
            case CUES -> cues() ? "On" : "Off";
            case VOICE -> speaker() == -1 ? "Rotate" : String.valueOf(SPEAKERS.indexOf(speaker()));
        };
    }

    static PracticeLog log() { return practice; }
    static boolean enabled() { return prefs.listen; }
    static boolean labels() { return prefs.labels; }
    static boolean pinyin() { return prefs.pinyin; }
    static boolean cues() { return prefs.cues; }
    static int speaker() { return prefs.speaker; }
    static String error() { return error; }
    static Situation scene(String id) { return SCENES.get(id); }
    static Lesson.Line cue(String key) { return CUES.get(key); }

    static String goal(TutorBridge.Context ctx) {
        Situation scene = scene(ctx.scene());
        if (scene == null) return ctx.goal();
        if (ctx.goal().startsWith("Review · ") && scene.goals() != null) {
            Lesson lesson = Offline.BY_ID.get(ctx.scene());
            for (int i = 0; i < lesson.turns().size(); i++) {
                if (ctx.goal().equals("Review · " + lesson.turns().get(i).goal())) return scene.goals().get(i);
            }
        }
        return scene.tasks().getOrDefault(ctx.focus(), ctx.goal());
    }

    private static final class Offline {
        static final Map<String, Lesson> BY_ID = Lesson.load().stream().collect(
                java.util.stream.Collectors.toMap(Lesson::id, lesson -> lesson));
    }
}
