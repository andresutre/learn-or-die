package dev.everyday.mandarin;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class ReviewBook {
    public record Card(Lesson lesson, int turnIndex) {}

    private record Key(String lessonId, String phrase) {
        static Key of(Lesson lesson, int turnIndex) {
            Lesson.Turn turn = lesson.turns().get(turnIndex);
            return new Key(lesson.id(), turn.choices().get(turn.correct()).zh());
        }
    }

    private record Schedule(int step, long dueMillis) {}

    private static final Gson GSON = new Gson();
    private static final TypeAdapter<JsonElement> JSON = GSON.getAdapter(JsonElement.class);
    private static final long RETRY_MILLIS = Duration.ofMinutes(10).toMillis();
    private static final List<Duration> INTERVALS = List.of(
            Duration.ofDays(1), Duration.ofDays(3), Duration.ofDays(7), Duration.ofDays(14), Duration.ofDays(30));

    private final Path file;
    private final Map<Key, Schedule> schedules = new HashMap<>();
    private boolean readFailed;
    private String error;

    private ReviewBook(Path file) {
        this.file = file.toAbsolutePath();
    }

    public static ReviewBook load(Path file) {
        ReviewBook book = new ReviewBook(file);
        try (Reader reader = Files.newBufferedReader(book.file, StandardCharsets.UTF_8);
             JsonReader json = new JsonReader(reader)) {
            JsonElement document = JSON.read(json);
            if (!document.isJsonArray() || json.peek() != JsonToken.END_DOCUMENT) {
                throw new JsonParseException("Expected a complete review list");
            }
            for (JsonElement element : document.getAsJsonArray()) {
                JsonObject row = element.getAsJsonObject();
                Key key = new Key(requiredText(row, "lessonId"), requiredText(row, "phrase"));
                long step = requiredInteger(row, "step");
                if (step < 0 || step > INTERVALS.size()) {
                    throw new JsonParseException("Invalid review step");
                }
                Schedule schedule = new Schedule((int) step, requiredInteger(row, "dueMillis"));
                if (book.schedules.putIfAbsent(key, schedule) != null) {
                    throw new JsonParseException("Duplicate review card");
                }
            }
        } catch (NoSuchFileException exception) {
            return book;
        } catch (IOException | JsonParseException | IllegalStateException | SecurityException exception) {
            book.schedules.clear();
            book.readFailed = true;
            book.error = "Couldn't load review progress. Changes are session-only.";
        }
        return book;
    }

    public void answer(Lesson lesson, int turnIndex, boolean correct, long nowMillis) {
        answer(lesson, turnIndex, correct, nowMillis, false);
    }

    void answer(Lesson lesson, int turnIndex, boolean correct, long nowMillis, boolean assisted) {
        Key key = Key.of(lesson, turnIndex);
        Schedule current = schedules.get(key);
        if (correct && current != null && nowMillis < current.dueMillis()) {
            return;
        }

        int step = 0;
        long interval = RETRY_MILLIS;
        if (correct && assisted) {
            step = current == null ? 0 : current.step();
        } else if (correct) {
            step = current == null ? 1 : Math.min(current.step() + 1, INTERVALS.size());
            interval = INTERVALS.get(step - 1).toMillis();
        }
        long dueMillis = Math.min(nowMillis, Long.MAX_VALUE - interval) + interval;
        schedules.put(key, new Schedule(step, dueMillis));
        if (!readFailed) {
            save();
        }
    }

    public int level(Lesson lesson, int turnIndex) {
        Schedule schedule = schedules.get(Key.of(lesson, turnIndex));
        return schedule == null ? 0 : Math.min(2, schedule.step());
    }

    public List<Card> due(List<Lesson> lessons, long nowMillis) {
        List<Card> cards = new ArrayList<>();
        for (Lesson lesson : lessons) {
            for (int turnIndex = 0; turnIndex < lesson.turns().size(); turnIndex++) {
                Schedule schedule = schedules.get(Key.of(lesson, turnIndex));
                if (schedule != null && schedule.dueMillis() <= nowMillis) {
                    cards.add(new Card(lesson, turnIndex));
                }
            }
        }
        cards.sort(Comparator.comparingLong(card ->
                schedules.get(Key.of(card.lesson(), card.turnIndex())).dueMillis()));
        return List.copyOf(cards);
    }

    public int learned(Lesson lesson) {
        int count = 0;
        for (int turnIndex = 0; turnIndex < lesson.turns().size(); turnIndex++) {
            if (level(lesson, turnIndex) > 0) {
                count++;
            }
        }
        return count;
    }

    public String error() {
        return error;
    }

    private void save() {
        JsonArray document = new JsonArray();
        for (var entry : schedules.entrySet()) {
            Key key = entry.getKey();
            Schedule schedule = entry.getValue();
            JsonObject row = new JsonObject();
            row.addProperty("lessonId", key.lessonId());
            row.addProperty("phrase", key.phrase());
            row.addProperty("step", schedule.step());
            row.addProperty("dueMillis", schedule.dueMillis());
            document.add(row);
        }
        try {
            Path directory = Files.createDirectories(file.getParent());
            Path temporary = Files.createTempFile(directory, "mandarin-review-", ".tmp");
            try {
                Files.writeString(temporary, GSON.toJson(document), StandardCharsets.UTF_8);
                Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                error = null;
            } finally {
                Files.deleteIfExists(temporary);
            }
        } catch (IOException | SecurityException exception) {
            error = "Couldn't save review progress.";
        }
    }

    private static String requiredText(JsonObject row, String name) {
        JsonElement value = row.get(name);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()
                || value.getAsString().isBlank()) {
            throw new JsonParseException("Expected text in " + name);
        }
        return value.getAsString();
    }

    private static long requiredInteger(JsonObject row, String name) {
        JsonElement value = row.get(name);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
            throw new JsonParseException("Expected an integer in " + name);
        }
        try {
            return value.getAsBigDecimal().longValueExact();
        } catch (ArithmeticException | NumberFormatException exception) {
            throw new JsonParseException("Invalid integer in " + name, exception);
        }
    }
}
