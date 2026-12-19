package dev.everyday.mandarin;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.util.Util;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Map;

final class Immersion {
    record Situation(String name, List<String> goals, String challenge, Map<String, String> tasks) {}
    enum Setting {
        LISTEN("Listen first"), LABELS("Item names"), PINYIN("Item pinyin"), CUES("World audio"),
        PACE("World prompts"), VOICE("Tutor voice"), GUIDANCE("提示  Hints after a pause"),
        ACTIONS("Action captions"), PORTRAIT("Teacher portrait");
        final String label;
        Setting(String label) { this.label = label; }
    }

    enum Pace {
        NORMAL("Normal · 45s", 45), OFTEN("Often · 20s", 20), CALM("Calm · 90s", 90),
        AMBIENT("Listen only", 45), OFF("Off", 0);

        final String label;
        final int seconds;

        Pace(String label, int seconds) {
            this.label = label;
            this.seconds = seconds;
        }
    }

    private static final Map<String, Situation> SCENES = Lesson.read("situations",
            new TypeToken<Map<String, Situation>>() {}.getType());
    private static final Map<String, Lesson.Line> CUES = Lesson.read("everyday",
            new TypeToken<Map<String, Lesson.Line>>() {}.getType());
    private static final List<Integer> SPEAKERS = List.of(-1, 3, 5, 7);
    private static final Gson JSON = new Gson();
    private static final RecentWorldEvent RECENT = new RecentWorldEvent();
    private static final class Preferences {
        boolean listen = true;
        boolean labels = true;
        boolean pinyin;
        boolean cues = true;
        boolean guidance = true;
        boolean actions = true;
        boolean portrait = true;
        Teacher teacher = Teacher.MEI;
        Pace pace = Pace.NORMAL;
        int speaker = -1;
    }

    private static Preferences prefs = new Preferences();
    private static Path file;
    private static PracticeLog practice;
    private static WorldDeck deck;
    private static TutorPlan tutor;
    private static String error;
    private static boolean damaged;

    static void init() {
        Path config = FabricLoader.getInstance().getConfigDir();
        practice = PracticeLog.load(config.resolve("everyday-mandarin-practice.tsv"));
        tutor = TutorPlan.load(config.resolve("everyday-mandarin-tutor.json"));
        deck = new WorldDeck(WorldCard.load(), practice, new java.util.Random());
        file = config.resolve("everyday-mandarin-immersion.json");
        if (Files.notExists(file)) return;
        try {
            if (Files.size(file) > 4096) throw new IOException();
            Preferences loaded = JSON.fromJson(Files.readString(file), Preferences.class);
            if (loaded == null || loaded.pace == null || !SPEAKERS.contains(loaded.speaker)) throw new IOException();
            if (loaded.teacher == null) loaded.teacher = Teacher.MEI;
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
            case GUIDANCE -> prefs.guidance = !prefs.guidance;
            case ACTIONS -> {
                prefs.actions = !prefs.actions;
                if (!prefs.actions && recentAction() != null) clearRecentEvent();
            }
            case PORTRAIT -> prefs.portrait = !prefs.portrait;
            case PACE -> {
                prefs.pace = Pace.values()[(prefs.pace.ordinal() + 1) % Pace.values().length];
                if (prefs.pace == Pace.OFF) clearRecentEvent();
            }
            case VOICE -> prefs.speaker = SPEAKERS.get((SPEAKERS.indexOf(prefs.speaker) + 1) % SPEAKERS.size());
        }
        save();
    }

    static void chooseTeacher(Teacher teacher) {
        prefs.teacher = teacher;
        save();
    }

    private static void save() {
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
            case GUIDANCE -> guidance() ? "On" : "Off";
            case ACTIONS -> actions() ? "On" : "Off";
            case PORTRAIT -> portrait() ? "On" : "Off";
            case PACE -> prefs.pace.label;
            case VOICE -> speaker() == -1 ? "Rotate" : String.valueOf(SPEAKERS.indexOf(speaker()));
        };
    }

    static Pace pace() { return prefs.pace; }
    static WorldDeck deck() { return deck; }
    static PracticeLog log() { return practice; }
    static boolean enabled() { return prefs.listen; }
    static boolean labels() { return prefs.labels; }
    static boolean pinyin() { return prefs.pinyin; }
    static boolean cues() { return prefs.cues; }
    static boolean guidance() { return prefs.guidance; }
    static boolean actions() { return prefs.actions; }
    static boolean portrait() { return prefs.portrait; }
    static Teacher teacher() { return prefs.teacher; }
    static TutorPlan tutor() { return tutor; }
    static int speaker() { return prefs.speaker; }
    static String error() { return error; }
    static Situation scene(String id) { return SCENES.get(id); }
    static Lesson.Line cue(String key) { return CUES.get(key); }
    static void observeEvent(WorldEvent event) { RECENT.observe(event, Util.getMeasuringTimeMs()); }
    static void rememberAction(ActionLesson lesson) { RECENT.rememberAction(lesson, Util.getMeasuringTimeMs()); }
    static ActionLesson recentAction() { return RECENT.actionAt(Util.getMeasuringTimeMs()); }
    static void rememberPrompt(WorldCard card) { RECENT.rememberPrompt(card, Util.getMeasuringTimeMs()); }
    static WorldCard recentPrompt() { return RECENT.promptAt(Util.getMeasuringTimeMs()); }
    static void clearRecentEvent() { RECENT.clear(); }
    static WorldEvent recentEvent() {
        return pace() == Pace.OFF ? null : RECENT.eventAt(Util.getMeasuringTimeMs());
    }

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
