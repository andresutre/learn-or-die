package dev.everyday.mandarin;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.StringReader;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

final class TutorBridge {
    record Choice(String id, String label) {}
    record Message(String role, String text) {}
    record Context(String scene, String situation, String goal, String focus, int level, String review) {}
    record Turn(String zh, String py, String en, String note, String better, String result,
                String focus, String phrase, boolean done, String guide) {
        Turn {
            if (done || guide == null || !guide.matches("[\u3400-\u4dbf\u4e00-\u9fff]{1,16}")) guide = "";
        }
    }
    record Teaching(String explanation, String zh, String py, String en, String practice) {}
    record Request(String action, String account, String model, Context context, List<Message> history, String answer) {}
    record Reply(boolean ok, String error, String active, List<Choice> accounts, boolean welcome,
                 List<Choice> models, Turn turn, Teaching teaching) {}

    @FunctionalInterface
    interface Launcher {
        Process start() throws IOException;
    }

    private static final Gson JSON = new GsonBuilder().serializeNulls().create();
    private static final int MAX_BYTES = 64 * 1024;
    private static final Set<String> ACTIONS = Set.of("status", "login", "logout", "dismiss", "models", "turn", "teach");
    private static final Set<String> ERRORS = Set.of("signin", "denied", "unavailable", "timeout",
            "busy", "invalid", "limit", "network", "model", "plan", "permission");
    private static final Set<String> FOCUSES = Set.of("price", "quantity", "ordering", "directions", "time",
            "requests", "description", "location");

    private final Launcher launcher;
    private final long loginTimeoutMillis;
    private final long requestTimeoutMillis;
    private Attempt active;
    private Reply reply;

    private final class Attempt {
        private final Thread worker;
        private final boolean guide;
        private boolean cancelled;

        private Attempt(Request request) {
            guide = request.action().equals("turn") && Immersion.guidance();
            worker = background("Mandarin tutor", () -> run(this, request));
        }
    }

    TutorBridge() {
        this(() -> startInstalledHelper(FabricLoader.getInstance().getGameDir()), 210_000, 60_000);
    }

    TutorBridge(Launcher launcher, long loginTimeoutMillis, long requestTimeoutMillis) {
        this.launcher = launcher;
        this.loginTimeoutMillis = loginTimeoutMillis;
        this.requestTimeoutMillis = requestTimeoutMillis;
    }

    synchronized void submit(Request request) {
        if (active != null) {
            return;
        }
        if (!validRequest(request) || request.history().stream().anyMatch(message -> message == null)) {
            reply = error("invalid");
            return;
        }
        Request snapshot = new Request(request.action(), request.account(), request.model(), request.context(),
                List.copyOf(request.history()), request.answer());
        reply = null;
        active = new Attempt(snapshot);
        active.worker.start();
    }

    synchronized boolean busy() {
        return active != null;
    }

    synchronized Reply poll() {
        Reply completed = reply;
        reply = null;
        return completed;
    }

    synchronized void cancel() {
        reply = null;
        if (active != null) {
            active.cancelled = true;
            active.worker.interrupt();
        }
    }

    private void run(Attempt attempt, Request request) {
        Reply completed = error("unavailable");
        try {
            completed = exchange(request, attempt.guide);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (TimeoutException e) {
            completed = error("timeout");
        } catch (IllegalArgumentException | CharacterCodingException e) {
            completed = error("invalid");
        } catch (ExecutionException e) {
            if (e.getCause() instanceof IllegalArgumentException) {
                completed = error("invalid");
            }
        } catch (IOException | RuntimeException ignored) {
        } finally {
            synchronized (this) {
                if (!attempt.cancelled) {
                    reply = completed;
                }
                active = null;
            }
        }
    }

    private Reply exchange(Request request, boolean guide)
            throws IOException, InterruptedException, TimeoutException, ExecutionException {
        JsonObject payload = JSON.toJsonTree(request).getAsJsonObject();
        if (guide) payload.addProperty("guide", true);
        byte[] input = JSON.toJson(payload).getBytes(StandardCharsets.UTF_8);
        if (input.length > MAX_BYTES) {
            return error("invalid");
        }
        long timeoutMillis = request.action().equals("login") ? loginTimeoutMillis : requestTimeoutMillis;
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMillis);
        if (Thread.interrupted()) {
            throw new InterruptedException();
        }
        Process process = launcher.start();
        if (process == null) {
            return error("missing");
        }
        FutureTask<byte[]> io = new FutureTask<>(() -> transfer(process, input));
        Thread shutdown = background("Mandarin tutor shutdown", () -> terminate(process));
        Runtime runtime = Runtime.getRuntime();
        boolean shutdownRegistered = false;
        try {
            runtime.addShutdownHook(shutdown);
            shutdownRegistered = true;
            background("Mandarin tutor I/O", io).start();
            byte[] output = io.get(remaining(deadline), TimeUnit.NANOSECONDS);
            if (!process.waitFor(remaining(deadline), TimeUnit.NANOSECONDS)) {
                throw new TimeoutException();
            }
            if (process.exitValue() != 0) {
                return error("unavailable");
            }
            String json = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(output)).toString();
            return parseReply(request, json);
        } finally {
            try {
                terminate(process);
            } finally {
                io.cancel(true);
                if (shutdownRegistered) {
                    try {
                        runtime.removeShutdownHook(shutdown);
                    } catch (IllegalStateException ignored) {
                    }
                }
            }
        }
    }

    private static Process startInstalledHelper(Path gameDir) throws IOException {
        Path install = gameDir.toAbsolutePath().resolve("everyday-mandarin");
        Path python = install.resolve("voice/Scripts/python.exe");
        Path script = install.resolve("tutor/main.py");
        if (!Files.isRegularFile(python) || !Files.isRegularFile(script)) {
            return null;
        }
        return new ProcessBuilder(python.toString(), "-I", "-B", script.toString())
                .directory(script.getParent().toFile())
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start();
    }

    private static byte[] transfer(Process process, byte[] input) throws IOException {
        try (var stdin = process.getOutputStream()) {
            stdin.write(input);
        }
        try (var stdout = process.getInputStream()) {
            byte[] output = stdout.readNBytes(MAX_BYTES + 1);
            require(output.length <= MAX_BYTES);
            return output;
        }
    }

    private static long remaining(long deadline) {
        return Math.max(0, deadline - System.nanoTime());
    }

    private static void terminate(Process process) {
        if (process.isAlive()) {
            try {
                process.descendants().filter(TutorBridge::isPython).forEach(ProcessHandle::destroyForcibly);
            } finally {
                process.destroyForcibly();
            }
        }
    }

    private static boolean isPython(ProcessHandle process) {
        return process.info().command().map(command -> {
            String path = command.toLowerCase(Locale.ROOT).replace('\\', '/');
            return path.endsWith("/python.exe") || path.endsWith("/pythonw.exe");
        }).orElse(false);
    }

    private static Thread background(String name, Runnable work) {
        Thread thread = new Thread(work, name);
        thread.setDaemon(true);
        return thread;
    }

    private static boolean validRequest(Request request) {
        if (request == null || request.action() == null || !ACTIONS.contains(request.action())
                || request.account() == null || request.model() == null
                || request.answer() == null || request.history() == null || request.history().size() > 10) {
            return false;
        }
        if (request.action().equals("teach")) {
            List<Message> history = request.history();
            if (request.context() == null || !validText(request.answer(), 1000, false)
                    || history.size() > 5 || history.size() % 2 == 0) {
                return false;
            }
            for (int i = 0; i < history.size(); i++) {
                Message line = history.get(i);
                String role = i % 2 == 0 ? "assistant" : "user";
                if (line == null || !role.equals(line.role()) || !validText(line.text(), 1000, false)) {
                    return false;
                }
            }
            return hasHanzi(history.get(0).text());
        }
        if (!request.action().equals("turn")) {
            return request.context() == null && request.history().isEmpty() && request.answer().isEmpty();
        }
        return request.context() != null && (!request.answer().isBlank() || request.history().isEmpty());
    }

    static Reply parseReply(Request request, String json) {
        try (JsonReader reader = new JsonReader(new StringReader(json))) {
            JsonObject response = JSON.getAdapter(JsonElement.class).read(reader).getAsJsonObject();
            require(reader.peek() == JsonToken.END_DOCUMENT);
            if (!bool(response, "ok")) {
                fields(response, "ok", "error");
                String code = string(response, "error", 16, false);
                return error(ERRORS.contains(code) ? code : "invalid");
            }
            return switch (request.action()) {
                case "status", "login", "logout", "dismiss" -> parseStatus(response);
                case "models" -> {
                    fields(response, "ok", "models");
                    List<Choice> models = choices(response, "models", 128);
                    require(!models.isEmpty());
                    yield new Reply(true, "", "", List.of(), false, models, null, null);
                }
                case "turn" -> {
                    fields(response, "ok", "turn");
                    Turn turn = parseTurn(request, response.getAsJsonObject("turn"));
                    yield new Reply(true, "", "", List.of(), false, List.of(), turn, null);
                }
                case "teach" -> {
                    fields(response, "ok", "teaching");
                    Teaching teaching = parseTeaching(response.getAsJsonObject("teaching"));
                    yield new Reply(true, "", "", List.of(), false, List.of(), null, teaching);
                }
                default -> error("invalid");
            };
        } catch (IOException | RuntimeException e) {
            return error("invalid");
        }
    }

    private static Reply parseStatus(JsonObject response) {
        fields(response, "ok", "active", "accounts", "welcome");
        List<Choice> accounts = choices(response, "accounts", 32);
        String active = string(response, "active", 160, true);
        boolean welcome = bool(response, "welcome");
        require(active.isEmpty() ? !welcome : accounts.stream().anyMatch(account -> account.id().equals(active)));
        return new Reply(true, "", active, accounts, welcome, List.of(), null, null);
    }

    private static List<Choice> choices(JsonObject response, String name, int maximum) {
        var values = response.getAsJsonArray(name);
        require(values.size() <= maximum);
        List<Choice> choices = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        for (JsonElement value : values) {
            JsonObject choice = value.getAsJsonObject();
            fields(choice, "id", "label");
            String id = string(choice, "id", 160, false);
            require(ids.add(id));
            choices.add(new Choice(id, string(choice, "label", 160, false)));
        }
        return List.copyOf(choices);
    }

    private static boolean hasHanzi(String text) {
        return text.codePoints().anyMatch(c -> Character.UnicodeScript.of(c) == Character.UnicodeScript.HAN);
    }

    private static Teaching parseTeaching(JsonObject teaching) {
        fields(teaching, "explanation", "zh", "py", "en", "practice");
        String zh = string(teaching, "zh", 50, false);
        String py = string(teaching, "py", 220, false);
        require(hasHanzi(zh));
        require(Normalizer.normalize(py, Normalizer.Form.NFC).toLowerCase(Locale.ROOT)
                .matches(".*[āáǎàēéěèīíǐìōóǒòūúǔùǖǘǚǜ].*"));
        return new Teaching(string(teaching, "explanation", 180, false), zh, py,
                string(teaching, "en", 160, false), string(teaching, "practice", 100, false));
    }

    private static Turn parseTurn(Request request, JsonObject turn) {
        JsonElement guide = turn.remove("guide");
        fields(turn, "zh", "py", "en", "note", "better", "result", "focus", "phrase", "done");
        String result = string(turn, "result", 7, false);
        String focus = string(turn, "focus", 16, false);
        String phrase = string(turn, "phrase", 24, true);
        boolean done = bool(turn, "done");
        boolean starting = request.answer().isBlank() && request.history().isEmpty();
        require(starting ? result.equals("start") && phrase.isEmpty() && !done
                : Set.of("pass", "retry", "unclear").contains(result));
        require(FOCUSES.contains(focus));
        return new Turn(string(turn, "zh", 50, false), string(turn, "py", 220, false),
                string(turn, "en", 160, false), string(turn, "note", 100, true),
                string(turn, "better", 50, true), result, focus, phrase, done,
                guide != null && guide.isJsonPrimitive() && guide.getAsJsonPrimitive().isString()
                        ? guide.getAsString() : "");
    }

    private static void fields(JsonObject object, String... names) {
        require(object.keySet().equals(Set.of(names)));
    }

    private static boolean bool(JsonObject object, String name) {
        var field = object.getAsJsonPrimitive(name);
        require(field != null && field.isBoolean());
        return field.getAsBoolean();
    }

    private static String string(JsonObject object, String name, int maximum, boolean optional) {
        var field = object.getAsJsonPrimitive(name);
        require(field != null && field.isString());
        String value = field.getAsString();
        require(validText(value, maximum, optional));
        return value;
    }

    private static boolean validText(String value, int maximum, boolean optional) {
        return value != null && value.codePointCount(0, value.length()) <= maximum
                && ((optional && value.isEmpty()) || !value.isBlank())
                && value.codePoints().noneMatch(character -> Character.isISOControl(character)
                        || switch (Character.getType(character)) {
                            case Character.FORMAT, Character.SURROGATE, Character.LINE_SEPARATOR,
                                    Character.PARAGRAPH_SEPARATOR -> true;
                            default -> false;
                        });
    }

    private static void require(boolean valid) {
        if (!valid) {
            throw new IllegalArgumentException();
        }
    }

    private static Reply error(String code) {
        return new Reply(false, code, "", List.of(), false, List.of(), null, null);
    }
}
