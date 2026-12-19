package dev.everyday.mandarin;

import com.google.gson.Gson;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

public record Lesson(String id, String title, List<Turn> turns, String practice, Line example) {
    public record Line(String zh, String py, String en) {}

    public record Turn(Line speaker, String goal, List<Line> choices, int correct, String tip) {}

    public static List<Lesson> load() {
        Lesson[] lessons = read("lessons", Lesson[].class);
        return List.of(lessons);
    }

    static <T> T read(String name, java.lang.reflect.Type type) {
        String path = "/assets/everyday_mandarin/" + name + ".json";
        InputStream resource = Lesson.class.getResourceAsStream(path);
        if (resource == null) {
            throw new IllegalStateException("Missing Mandarin lesson resource " + path);
        }

        try (InputStreamReader reader = new InputStreamReader(resource, StandardCharsets.UTF_8)) {
            return new Gson().fromJson(reader, type);
        } catch (IOException exception) {
            throw new UncheckedIOException("Could not read Mandarin lessons", exception);
        }
    }
}
