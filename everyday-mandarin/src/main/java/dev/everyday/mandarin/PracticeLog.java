package dev.everyday.mandarin;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.regex.Pattern;

public final class PracticeLog {
    public enum Skill { LISTEN, SPEAK, READ, RECALL }

    public record Totals(int attempts, int independent, int helped) {}

    private record Key(Skill skill, String id) {}

    private record Progress(Totals totals, int step, long dueMillis) {}

    private enum Priority { RETRY, DUE, NEW, EARLY }

    private record Candidate(String id, Priority priority, long order) {}

    private static final String FORMAT = "everyday-mandarin-practice-v1";
    private static final int MAX_ENTRIES = 1024;
    private static final int MAX_FILE_BYTES = MAX_ENTRIES * 128 + FORMAT.length() + 1;
    private static final int MAX_ATTEMPTS = Integer.MAX_VALUE / MAX_ENTRIES;
    private static final Pattern ID = Pattern.compile("[a-z0-9][a-z0-9_-]*(?:\\.[a-z0-9][a-z0-9_-]*)*");
    private static final List<Duration> INTERVALS = List.of(
            Duration.ofDays(1), Duration.ofDays(3), Duration.ofDays(7), Duration.ofDays(14), Duration.ofDays(30));
    private static final Progress UNSEEN = new Progress(new Totals(0, 0, 0), 0, 0);

    private final Path file;
    private final Map<Key, Progress> entries = new LinkedHashMap<>();
    private boolean readFailed;
    private String error;

    private PracticeLog(Path file) {
        this.file = file.toAbsolutePath();
    }

    public static PracticeLog load(Path file) {
        PracticeLog log = new PracticeLog(file);
        try (var input = Files.newInputStream(log.file, LinkOption.NOFOLLOW_LINKS)) {
            byte[] bytes = input.readNBytes(MAX_FILE_BYTES + 1);
            if (bytes.length > MAX_FILE_BYTES) {
                throw new IllegalArgumentException("Practice file is too large");
            }
            log.read(new String(bytes, StandardCharsets.US_ASCII));
        } catch (NoSuchFileException exception) {
            return log;
        } catch (IOException | IllegalArgumentException | SecurityException exception) {
            log.entries.clear();
            log.readFailed = true;
            log.error = "Couldn't load the practice log. Changes are session-only.";
        }
        return log;
    }

    public synchronized void record(Skill skill, String id, boolean correct, boolean helped, long nowMillis) {
        Objects.requireNonNull(skill);
        if (!validId(id)) {
            return;
        }
        Key key = new Key(skill, id);
        Progress previous = entries.getOrDefault(key, UNSEEN);
        if (previous == UNSEEN && entries.size() >= MAX_ENTRIES) {
            return;
        }

        Totals totals = previous.totals();
        if (totals.attempts() == MAX_ATTEMPTS) {
            return;
        }
        totals = new Totals(totals.attempts() + 1,
                totals.independent() + (correct && !helped ? 1 : 0),
                totals.helped() + (correct && helped ? 1 : 0));

        int step = previous.step();
        long due = previous.dueMillis();
        if (skill == Skill.LISTEN) {
            long now = Math.max(0, nowMillis);
            if (!correct || helped) {
                step = 0;
                due = now;
            } else if (step == 0 || due <= now) {
                step = Math.min(step + 1, INTERVALS.size());
                long interval = INTERVALS.get(step - 1).toMillis();
                due = Math.min(now, Long.MAX_VALUE - interval) + interval;
            }
        }
        entries.put(key, new Progress(totals, step, due));
        if (!readFailed) {
            save();
        }
    }

    public synchronized Totals totals(Skill skill) {
        int attempts = 0;
        int independent = 0;
        int helped = 0;
        for (var entry : entries.entrySet()) {
            if (entry.getKey().skill() == skill) {
                Totals totals = entry.getValue().totals();
                attempts += totals.attempts();
                independent += totals.independent();
                helped += totals.helped();
            }
        }
        return new Totals(attempts, independent, helped);
    }

    public synchronized Totals totals(Skill skill, String id) {
        return entries.getOrDefault(new Key(skill, id), UNSEEN).totals();
    }

    public synchronized boolean needsPractice(Skill skill, String id, long nowMillis) {
        Progress progress = entries.get(new Key(skill, id));
        return skill == Skill.LISTEN && progress != null
                && (progress.step() == 0 || progress.dueMillis() <= nowMillis);
    }

    public synchronized List<String> select(List<String> availableIds, int count, long nowMillis, Random random) {
        if (count <= 0) {
            return List.of();
        }
        List<Candidate> cards = new ArrayList<>();
        for (String id : new LinkedHashSet<>(availableIds)) {
            if (validId(id)) {
                cards.add(candidate(id, entries.get(new Key(Skill.LISTEN, id)), nowMillis));
            }
        }
        Collections.shuffle(cards, random);
        cards.sort(Comparator.comparing(Candidate::priority).thenComparingLong(Candidate::order));

        int size = Math.min(count, cards.size());
        List<String> selected = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            selected.add(cards.get(i).id());
        }
        if (size >= 2 && size < cards.size() && cards.get(size - 1).priority().compareTo(Priority.NEW) < 0) {
            for (int i = size; i < cards.size(); i++) {
                if (cards.get(i).priority() == Priority.NEW) {
                    selected.set(size - 1, cards.get(i).id());
                    break;
                }
            }
        }
        return List.copyOf(selected);
    }

    public synchronized String error() {
        return error;
    }

    private static Candidate candidate(String id, Progress progress, long now) {
        if (progress == null) {
            return new Candidate(id, Priority.NEW, 0);
        }
        if (progress.step() == 0) {
            return new Candidate(id, Priority.RETRY, progress.dueMillis());
        }
        if (progress.dueMillis() <= now) {
            return new Candidate(id, Priority.DUE, progress.dueMillis());
        }
        return new Candidate(id, Priority.EARLY, progress.totals().attempts());
    }

    private static boolean validId(String id) {
        return id != null && id.length() <= 64 && ID.matcher(id).matches();
    }

    private void read(String document) {
        List<String> rows = document.lines().limit(MAX_ENTRIES + 2).toList();
        if (rows.isEmpty() || !FORMAT.equals(rows.get(0)) || rows.size() > MAX_ENTRIES + 1
                || !document.endsWith("\n")) {
            throw new IllegalArgumentException("Invalid practice file");
        }
        for (int i = 1; i < rows.size(); i++) {
            String[] fields = rows.get(i).split("\t", -1);
            if (fields.length != 7 || !validId(fields[1])) {
                throw new IllegalArgumentException("Invalid practice entry");
            }
            Skill skill = Skill.valueOf(fields[0]);
            int attempts = Integer.parseInt(fields[2]);
            int independent = Integer.parseInt(fields[3]);
            int helped = Integer.parseInt(fields[4]);
            int step = Integer.parseInt(fields[5]);
            long due = Long.parseLong(fields[6]);
            if (attempts <= 0 || attempts > MAX_ATTEMPTS || independent < 0 || helped < 0
                    || independent > attempts || helped > attempts - independent
                    || step < 0 || step > INTERVALS.size() || step > independent || due < 0
                    || (skill != Skill.LISTEN && (step != 0 || due != 0))) {
                throw new IllegalArgumentException("Invalid practice progress");
            }
            Progress progress = new Progress(new Totals(attempts, independent, helped), step, due);
            if (entries.putIfAbsent(new Key(skill, fields[1]), progress) != null) {
                throw new IllegalArgumentException("Duplicate practice entry");
            }
        }
    }

    private void save() {
        StringBuilder document = new StringBuilder(FORMAT).append('\n');
        for (var entry : entries.entrySet()) {
            Key key = entry.getKey();
            Progress progress = entry.getValue();
            Totals totals = progress.totals();
            document.append(key.skill()).append('\t').append(key.id()).append('\t')
                    .append(totals.attempts()).append('\t').append(totals.independent()).append('\t')
                    .append(totals.helped()).append('\t').append(progress.step()).append('\t')
                    .append(progress.dueMillis()).append('\n');
        }
        try {
            Path directory = Files.createDirectories(file.getParent());
            Path temporary = Files.createTempFile(directory, "mandarin-practice-", ".tmp");
            try {
                Files.writeString(temporary, document, StandardCharsets.US_ASCII,
                        StandardOpenOption.WRITE, StandardOpenOption.SYNC);
                Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                error = null;
            } finally {
                Files.deleteIfExists(temporary);
            }
        } catch (IOException | SecurityException exception) {
            error = "Couldn't save the practice log.";
        }
    }
}
