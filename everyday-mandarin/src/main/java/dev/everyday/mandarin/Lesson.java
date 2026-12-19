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
        String path = "/assets/everyday_mandarin/lessons.json";
        InputStream resource = Lesson.class.getResourceAsStream(path);
        if (resource == null) {
            throw new IllegalStateException("Missing Mandarin lesson resource " + path);
        }

        try (InputStreamReader reader = new InputStreamReader(resource, StandardCharsets.UTF_8)) {
            Lesson[] lessons = new Gson().fromJson(reader, Lesson[].class);
            return List.of(lessons);
        } catch (IOException exception) {
            throw new UncheckedIOException("Could not read Mandarin lessons", exception);
        }
    }
}
