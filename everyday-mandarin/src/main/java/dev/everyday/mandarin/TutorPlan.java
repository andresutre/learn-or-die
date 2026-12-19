package dev.everyday.mandarin;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.google.gson.TypeAdapter;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static java.util.Map.entry;

final class TutorPlan {
    private enum Focus {
        PRICE("多少钱", "太贵了", "便宜一点", "一共多少钱"),
        QUANTITY("我要两个", "一共几个", "只要一个", "就够了", "半碗", "两份", "两个", "一份"),
        ORDERING("我想点", "来一份", "我要一份", "我要点菜", "还有什么", "我想要", "打包"),
        DIRECTIONS("怎么走", "往左拐", "往右拐", "一直走", "走路要多久"),
        TIME("几点", "什么时候", "有空吗", "下午三点", "改到明天", "要多久"),
        REQUESTS("可以吗", "能不能", "麻烦您", "请帮我", "我来吧", "请别放", "能送到家吗", "请问"),
        DESCRIPTION("什么样的", "多宽", "多大", "有点小", "合适", "漏水", "大一点"),
        LOCATION("在哪里", "在哪儿", "离这儿远吗", "在附近", "在对面");

        private final List<String> phrases;

        Focus(String... phrases) {
            this.phrases = List.of(phrases);
        }

        String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        static Focus find(String id) {
            for (Focus focus : values()) {
                if (focus.id().equals(id)) {
                    return focus;
                }
            }
            return null;
        }
    }

    private record Scene(String id, String situation, Focus first, Map<Focus, String> goals) {
        TutorBridge.Context context(Focus skill, int level, String review, String prefix) {
            return new TutorBridge.Context(id, situation, prefix + goals.get(skill), skill.id(), level, review);
        }
    }

    private record Progress(Focus skill, int step, long due, boolean retry, int mistakes, String scene, String phrase) {
        String key() {
            return skill.id() + "/" + phrase;
        }

        boolean needsReview(long now) {
            return retry || due <= now;
        }

        int level() {
            return Math.min(step, 2);
        }
    }

    private record Course(TutorLanguage stage, int earned, boolean retry) {
        Course assess(boolean pass, Support support) {
            if (!pass) {
                return retry ? new Course(stage.step(-1), 0, false) : new Course(stage, earned, true);
            }
            if (support == Support.HELP) {
                return this;
            }
            return earned + 1 == STAGE_GOAL
                    ? new Course(stage.step(1), 0, false)
                    : new Course(stage, earned + 1, false);
        }
    }

    private record Save(int version, long day, int passes, Map<String, Progress> drills, Course course, String mode) {}

    private static final Gson GSON = new Gson();
    private static final TypeAdapter<Save> SAVE = GSON.getAdapter(Save.class);
    private static final int VERSION = 2;
    private static final int STAGE_GOAL = 3;
    private static final int DAILY_GOAL = 3;
    private static final long RETRY_INTERVAL = Duration.ofMinutes(10).toMillis();
    private static final List<Duration> PASS_INTERVALS = List.of(
            Duration.ofDays(1), Duration.ofDays(3), Duration.ofDays(7), Duration.ofDays(14), Duration.ofDays(30));

    private static final List<Scene> SCENES = List.of(
            new Scene("market", "Fruit stall. Play a seller with apples, pears and oranges.",
                    Focus.PRICE, Map.of(
                            Focus.PRICE, "Ask the price and buy two apples.",
                            Focus.QUANTITY, "Buy two pears and three oranges.")),
            new Scene("cafe", "Lunch counter. Play a cashier taking a takeaway order.",
                    Focus.ORDERING, Map.of(
                            Focus.ORDERING, "Order noodles to go.",
                            Focus.REQUESTS, "Ask for your noodles without chili.",
                            Focus.QUANTITY, "Order two portions of dumplings.")),
            new Scene("directions", "City intersection. Play a passerby near a subway station.",
                    Focus.DIRECTIONS, Map.of(
                            Focus.DIRECTIONS, "Ask how to get to the subway and confirm a turn.",
                            Focus.TIME, "Ask how long it takes to walk to the station.",
                            Focus.LOCATION, "Find the subway entrance near the crossroads.")),
            new Scene("farm", "Community garden. Play a neighbour sharing seedlings and tools.",
                    Focus.QUANTITY, Map.of(
                            Focus.REQUESTS, "Suggest planting cucumbers and offer to water them.",
                            Focus.QUANTITY, "Ask for four cucumber seedlings.")),
            new Scene("kitchen", "Home kitchen. Play a friend making dinner with you.",
                    Focus.REQUESTS, Map.of(
                            Focus.REQUESTS, "Ask your friend to wash the vegetables and offer to chop them.",
                            Focus.QUANTITY, "Ask your friend to crack three eggs.")),
            new Scene("animals", "Neighbour's home. Play a neighbour asking you to feed their cat.",
                    Focus.TIME, Map.of(
                            Focus.TIME, "Confirm what time to feed the cat.",
                            Focus.QUANTITY, "Check how much food to put in the bowl.")),
            new Scene("furniture", "Furniture shop. Play a salesperson selling tables and desks.",
                    Focus.DESCRIPTION, Map.of(
                            Focus.DESCRIPTION, "Ask about the size of a small desk.",
                            Focus.PRICE, "Compare the prices of two desks.",
                            Focus.REQUESTS, "Ask if the shop can deliver the desk.")),
            new Scene("building", "Repair booking. Play a handyperson arranging a visit.",
                    Focus.REQUESTS, Map.of(
                            Focus.REQUESTS, "Ask the repair person to call when they arrive.",
                            Focus.TIME, "Arrange a visit tomorrow afternoon.",
                            Focus.DESCRIPTION, "Describe a leaking bathroom tap.")),
            new Scene("shopping", "Clothes shop. Play a salesperson helping a customer buy a jacket.",
                    Focus.PRICE, Map.of(
                            Focus.PRICE, "Ask the price of a jacket and ask if it can be cheaper.",
                            Focus.QUANTITY, "Check whether the shop has two jackets in your size.",
                            Focus.DESCRIPTION, "Describe the jacket size and style you want.",
                            Focus.REQUESTS, "Ask if the shop can deliver your jacket to your home.")),
            new Scene("clinic", "Clinic front desk. Play a receptionist booking a routine appointment.",
                    Focus.TIME, Map.of(
                            Focus.TIME, "Book a routine appointment for tomorrow afternoon.",
                            Focus.LOCATION, "Ask which floor the reception desk is on.",
                            Focus.REQUESTS, "Ask to reschedule the appointment.")),
            new Scene("renting", "Apartment viewing. Play a property agent showing a flat.",
                    Focus.PRICE, Map.of(
                            Focus.PRICE, "Ask the monthly rent and whether it includes utilities.",
                            Focus.DESCRIPTION, "Ask about the size and condition of the living room.",
                            Focus.LOCATION, "Find out where the flat is relative to the subway.",
                            Focus.TIME, "Arrange an evening apartment viewing.")),
            new Scene("social", "Weekend plans. Play a friend arranging to meet up at a park.",
                    Focus.TIME, Map.of(
                            Focus.TIME, "Agree on a time to meet your friend on Saturday.",
                            Focus.LOCATION, "Confirm which park entrance to meet at.",
                            Focus.REQUESTS, "Invite your friend to lunch after the walk.")),
            new Scene("transport", "Railway station. Play an attendant helping a passenger.",
                    Focus.LOCATION, Map.of(
                            Focus.LOCATION, "Check which platform your train leaves from.",
                            Focus.DIRECTIONS, "Ask how to get to the platform and confirm the way.",
                            Focus.TIME, "Ask when the next train leaves.")),
            new Scene("restaurant", "Sit-down restaurant. Play a server taking an order for a group.",
                    Focus.ORDERING, Map.of(
                            Focus.ORDERING, "Order a vegetable dish and ask to take leftovers home.",
                            Focus.QUANTITY, "Ask for a half bowl of rice for one guest.",
                            Focus.REQUESTS, "Ask for your order without chili."))
    );

    private static final Map<String, Focus> OFFLINE_SKILLS = Map.ofEntries(
            entry("苹果多少钱一个？", Focus.PRICE),
            entry("我要两个。", Focus.QUANTITY),
            entry("给您六块。", Focus.PRICE),
            entry("来一份炒饭。", Focus.ORDERING),
            entry("打包，谢谢您。", Focus.ORDERING),
            entry("请别放辣椒。", Focus.REQUESTS),
            entry("请问，地铁站怎么走？", Focus.DIRECTIONS),
            entry("在路口往左拐，对吗？", Focus.DIRECTIONS),
            entry("走路要多久？", Focus.TIME),
            entry("种点西红柿吧。", Focus.REQUESTS),
            entry("三棵就够了。", Focus.QUANTITY),
            entry("我来浇吧。", Focus.REQUESTS),
            entry("做个西红柿炒鸡蛋吧。", Focus.REQUESTS),
            entry("打两个吧。", Focus.QUANTITY),
            entry("我来切西红柿。", Focus.REQUESTS),
            entry("行，几点喂？", Focus.TIME),
            entry("喂多少猫粮？", Focus.QUANTITY),
            entry("半碗猫粮，再换水。", Focus.QUANTITY),
            entry("我想看看小餐桌。", Focus.REQUESTS),
            entry("这张多宽？", Focus.DESCRIPTION),
            entry("合适，能送到家吗？", Focus.REQUESTS),
            entry("厨房的水龙头漏水。", Focus.DESCRIPTION),
            entry("下午三点我在家。", Focus.TIME),
            entry("到了给我打个电话吧。", Focus.REQUESTS));

    private static final Map<String, List<String>> PHRASE_SCENES = Map.of(
            "半碗", List.of("animals", "restaurant"),
            "一份", List.of("cafe", "restaurant"),
            "两份", List.of("cafe", "restaurant"),
            "打包", List.of("cafe", "restaurant"),
            "改到明天", List.of("clinic", "building", "renting", "social"),
            "请别放", List.of("cafe", "restaurant"),
            "能送到家吗", List.of("furniture", "shopping"),
            "漏水", List.of("building", "renting"));

    static boolean matchesOfflineFocus(String phrase, String focus) {
        Focus skill = OFFLINE_SKILLS.get(phrase);
        return skill != null && skill.id().equals(focus);
    }

    private final Path file;
    private final Map<String, Progress> drills = new LinkedHashMap<>();
    private Course course = new Course(TutorLanguage.ENGLISH, 0, false);
    private TutorLanguage fixed;
    private long day;
    private int passes;
    private boolean readFailed;
    private String error;

    private TutorPlan(Path file) {
        this.file = file.toAbsolutePath();
    }

    static TutorPlan load(Path file) {
        TutorPlan plan = new TutorPlan(file);
        try {
            if (Files.size(plan.file) > 32768) {
                throw new IOException("Oversized tutor progress file");
            }
            try (Reader reader = Files.newBufferedReader(plan.file, StandardCharsets.UTF_8);
                 JsonReader json = new JsonReader(reader)) {
                Save saved = SAVE.read(json);
                if (json.peek() != JsonToken.END_DOCUMENT || !valid(saved)) {
                    throw new IOException("Invalid tutor progress");
                }
                if (saved.version() == VERSION) {
                    plan.fixed = "AUTO".equals(saved.mode()) ? null : TutorLanguage.valueOf(saved.mode());
                    plan.course = saved.course();
                }
                plan.drills.putAll(saved.drills());
                plan.day = saved.day();
                plan.passes = saved.passes();
            }
        } catch (NoSuchFileException exception) {
            return plan;
        } catch (IOException | JsonParseException | IllegalStateException | IllegalArgumentException
                 | SecurityException exception) {
            plan.readFailed = true;
            plan.error = "Couldn't load tutor progress. Changes are session-only.";
        }
        return plan;
    }

    TutorLanguage language() {
        return automaticLanguage() ? course.stage() : fixed;
    }

    boolean automaticLanguage() {
        return fixed == null;
    }

    String languageLabel() {
        if (fixed != null) return "Fixed · " + fixed.label();
        String progress = course.stage() == TutorLanguage.CHINESE_ONLY ? "" : " · " + course.earned() + "/" + STAGE_GOAL;
        return "Auto · " + course.stage().label() + progress;
    }

    void cycleLanguage() {
        if (automaticLanguage()) {
            fixed = TutorLanguage.ENGLISH;
        } else {
            fixed = fixed == TutorLanguage.CHINESE_ONLY ? null : fixed.step(1);
        }
        save();
    }

    List<TutorBridge.Context> choices(String suggested, List<Lesson> lessons, ReviewBook book, long nowMillis) {
        return choices(suggested, lessons, book, nowMillis, List.of());
    }

    List<TutorBridge.Context> choices(String suggested, List<Lesson> lessons, ReviewBook book, long nowMillis,
                                      List<String> worldSkills) {
        Scene preferred = scene(suggested);
        List<TutorBridge.Context> choices = new ArrayList<>();
        Focus worldSkill = worldSkills.stream().map(Focus::find)
                .filter(skill -> skill != null && !practiced(skill)).findFirst().orElse(null);
        choices.add(daily(preferred, lessons, book, nowMillis, worldSkill));
        for (Scene scene : SCENES) {
            choices.add(context(scene, scene.first(), ""));
        }
        return List.copyOf(choices);
    }

    enum Support { NONE, AUTO, HELP }

    void record(TutorBridge.Context context, TutorBridge.Turn turn, long nowMillis) {
        record(context, turn, nowMillis, Support.NONE);
    }

    void record(TutorBridge.Context context, TutorBridge.Turn turn, long nowMillis, Support support) {
        if (context == null || turn == null || scene(context.scene()) == null) {
            return;
        }
        Focus skill = Focus.find(turn.focus());
        boolean pass = "pass".equals(turn.result());
        if (skill == null || (!pass && !"retry".equals(turn.result()))) {
            return;
        }

        String phrase = turn.phrase() != null && skill.phrases.contains(turn.phrase()) ? turn.phrase() : "";
        Progress previous = drills.get(skill.id() + "/" + phrase);
        if (!phrase.isEmpty() && context.focus().equals(skill.id()) && context.review().equals(phrase)) {
            Progress generic = drills.remove(skill.id() + "/");
            if (previous == null) {
                previous = generic;
            }
        }
        int step = 0;
        long due = after(nowMillis, RETRY_INTERVAL);
        if (pass) {
            if (previous != null && previous.due() > nowMillis) {
                step = previous.step();
                due = previous.due();
            } else if (support == Support.HELP) {
                step = previous == null ? 0 : previous.step();
            } else {
                step = previous == null ? 1 : Math.min(PASS_INTERVALS.size(), previous.step() + 1);
                due = after(nowMillis, PASS_INTERVALS.get(step - 1).toMillis());
            }
        }
        int mistakes = previous == null ? 0 : previous.mistakes();
        Progress updated = new Progress(skill, step, due, !pass, pass ? mistakes : Math.min(mistakes + 1, 999),
                context.scene(), phrase);
        drills.put(updated.key(), updated);

        long today = epochDay(nowMillis);
        if (day != today) {
            passes = 0;
            day = today;
        }
        if (pass && support == Support.NONE) {
            passes = Math.min(DAILY_GOAL, passes + 1);
        }
        if (automaticLanguage()) {
            course = course.assess(pass, support);
        }
        save();
    }

    String summary(long nowMillis) {
        int today = day == epochDay(nowMillis) ? passes : 0;
        long reviews = drills.values().stream().filter(progress -> progress.needsReview(nowMillis)).count();
        return "Today " + today + "/" + DAILY_GOAL + " unaided · " + reviews + " to review";
    }

    String error() {
        return error;
    }

    private TutorBridge.Context daily(Scene preferred, List<Lesson> lessons, ReviewBook book, long now, Focus worldSkill) {
        var target = drills.values().stream()
                .filter(row -> row.needsReview(now))
                .min(Comparator.comparing((Progress row) -> !row.retry())
                        .thenComparingLong(Progress::due)
                        .thenComparingInt(row -> -row.mistakes()))
                .orElse(null);
        if (target != null) {
            Scene transfer = transfer(target.skill(), target, preferred);
            return context(transfer, target, target.retry() ? "Retry · " : "Recall · ");
        }
        TutorBridge.Context offline = offlineContext(book.due(lessons, Long.MAX_VALUE), book, true);
        if (offline == null) {
            offline = offlineContext(book.due(lessons, now), book, false);
        }
        if (offline != null) {
            return offline;
        }
        if (worldSkill != null) {
            if (preferred != null && preferred.goals().containsKey(worldSkill)) {
                return context(preferred, worldSkill, "");
            }
            for (Scene scene : SCENES) {
                if (scene.goals().containsKey(worldSkill)) {
                    return context(scene, worldSkill, "");
                }
            }
        }
        if (preferred != null && !practiced(preferred.first())) {
            return context(preferred, preferred.first(), "");
        }
        for (Scene scene : SCENES) {
            if (!practiced(scene.first())) {
                return context(scene, scene.first(), "");
            }
        }
        Scene next = preferred == null ? SCENES.get(Math.floorMod(epochDay(now), SCENES.size())) : preferred;
        return context(next, next.first(), "");
    }

    private TutorBridge.Context offlineContext(List<ReviewBook.Card> cards, ReviewBook book, boolean missedOnly) {
        for (ReviewBook.Card card : cards) {
            int level = book.level(card.lesson(), card.turnIndex());
            if (missedOnly && level > 0) {
                continue;
            }
            Scene scene = scene(card.lesson().id());
            Lesson.Turn turn = card.lesson().turns().get(card.turnIndex());
            String phrase = turn.choices().get(turn.correct()).zh();
            Focus skill = OFFLINE_SKILLS.get(phrase);
            if (scene != null && skill != null && !practiced(skill)) {
                return new TutorBridge.Context(scene.id(), scene.situation(), "Review · " + turn.goal(),
                        skill.id(), level, phrase);
            }
        }
        return null;
    }

    private static Scene transfer(Focus skill, Progress progress, Scene preferred) {
        List<String> compatible = PHRASE_SCENES.get(progress.phrase());
        if (preferred != null && !preferred.id().equals(progress.scene()) && preferred.goals().containsKey(skill)
                && (compatible == null || compatible.contains(preferred.id()))) {
            return preferred;
        }
        int previous = SCENES.indexOf(scene(progress.scene()));
        for (int offset = 1; offset <= SCENES.size(); offset++) {
            Scene candidate = SCENES.get((previous + offset) % SCENES.size());
            if (candidate.goals().containsKey(skill) && (compatible == null || compatible.contains(candidate.id()))) {
                return candidate;
            }
        }
        throw new IllegalStateException("Missing practice scenario for " + skill.id());
    }

    private boolean practiced(Focus focus) {
        return drills.values().stream().anyMatch(row -> row.skill() == focus);
    }

    private TutorBridge.Context context(Scene scene, Focus focus, String prefix) {
        Progress progress = drills.values().stream().filter(row -> row.skill() == focus)
                .min(Comparator.comparing((Progress row) -> !row.retry()).thenComparingLong(Progress::due))
                .orElse(null);
        if (progress == null) {
            return scene.context(focus, 0, "", prefix);
        }
        return scene.context(focus, progress.level(), "", prefix);
    }

    private TutorBridge.Context context(Scene scene, Progress progress, String prefix) {
        Focus focus = progress.skill();
        List<String> compatible = PHRASE_SCENES.get(progress.phrase());
        String review = progress.phrase();
        if (review.isEmpty() || (compatible != null && !compatible.contains(scene.id()))) {
            review = focus.phrases.get(0);
        }
        return scene.context(focus, progress.level(), review, prefix);
    }

    private static Scene scene(String id) {
        for (Scene scene : SCENES) {
            if (scene.id().equals(id)) {
                return scene;
            }
        }
        return null;
    }

    private static long after(long now, long interval) {
        return Math.min(now, Long.MAX_VALUE - interval) + interval;
    }

    private static long epochDay(long millis) {
        return Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay();
    }

    private static boolean valid(Save saved) {
        if (saved == null || (saved.version() != 1 && saved.version() != VERSION)
                || saved.passes() < 0 || saved.passes() > DAILY_GOAL
                || saved.drills() == null) {
            return false;
        }
        Course course = saved.course();
        if (saved.version() == VERSION && (saved.mode() == null || course == null || course.stage() == null
                || course.earned() < 0 || course.earned() >= STAGE_GOAL)) {
            return false;
        }
        for (var entry : saved.drills().entrySet()) {
            Progress progress = entry.getValue();
            if (progress == null || progress.skill() == null || !entry.getKey().equals(progress.key())
                    || progress.mistakes() < 0 || progress.mistakes() > 999
                    || progress.step() < 0 || progress.step() > PASS_INTERVALS.size()
                    || (progress.retry() && progress.step() != 0) || scene(progress.scene()) == null
                    || progress.phrase() == null
                    || (!progress.phrase().isEmpty() && !progress.skill().phrases.contains(progress.phrase()))) {
                return false;
            }
        }
        return true;
    }

    private void save() {
        if (readFailed) {
            return;
        }
        try {
            Path directory = Files.createDirectories(file.getParent());
            Path temporary = Files.createTempFile(directory, "mandarin-tutor-", ".tmp");
            try {
                String mode = automaticLanguage() ? "AUTO" : fixed.name();
                Files.writeString(temporary, SAVE.toJson(new Save(VERSION, day, passes, drills, course, mode)),
                        StandardCharsets.UTF_8);
                Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                error = null;
            } finally {
                Files.deleteIfExists(temporary);
            }
        } catch (IOException | SecurityException exception) {
            error = "Couldn't save tutor progress.";
        }
    }
}
