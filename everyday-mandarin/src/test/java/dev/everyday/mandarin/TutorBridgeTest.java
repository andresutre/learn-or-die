package dev.everyday.mandarin;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TutorBridgeTest {
    private static final TutorBridge.Context MARKET =
            new TutorBridge.Context("buy", "Market", "Buy two apples", "quantity", 0, "");
    private static final TutorBridge.Message PROMPT = new TutorBridge.Message("assistant", "要几个？");
    private static final TutorBridge.Message QUESTION = new TutorBridge.Message("user", "Why 两?");
    private static final TutorBridge.Message EXPLANATION = new TutorBridge.Message("assistant", "Use 两 before 个.");
    private static final String TEACHING = """
            {"ok":true,"teaching":{"explanation":"Use 两 before 个.","zh":"我要两个苹果。",
            "py":"Wǒ yào liǎng ge píngguǒ.","en":"I want two apples.","practice":"Ask for two pears."}}
            """;
    private static final String STATUS = """
            {"ok":true,"active":"saved","accounts":[{"id":"saved","label":"Mandarin user"}],"welcome":false}
            """;
    private static final String TURN = """
            {"ok":true,"turn":{"zh":"还要别的吗？","py":"Hái yào bié de ma?","en":"Anything else?",
            "note":"","better":"","result":"pass","focus":"quantity","phrase":"两个苹果","done":false}}
            """;

    @Test
    void exchangesOneUtf8RequestAndConsumesReplyOnce() throws Exception {
        var history = new ArrayList<>(List.of(new TutorBridge.Message("assistant", "要几个？")));
        var context = new TutorBridge.Context("buy", "Market", "Buy two apples", "quantity", 0, "");
        var request = new TutorBridge.Request("turn", "saved", "model", context, history, "两个苹果");
        String fixture = Immersion.guidance() ? "guided" : "turn";
        var bridge = new TutorBridge(() -> startFixture(fixture), 5_000, 5_000);

        try {
            bridge.submit(request);
            history.clear();
            TutorBridge.Reply reply = awaitReply(bridge);
            assertTrue(reply.ok(), reply.error());
            assertNull(reply.teaching());
            assertEquals("还要别的吗？", reply.turn().zh());
            assertEquals("两个苹果", reply.turn().phrase());
            assertEquals("", reply.turn().guide());
            assertFalse(bridge.busy());
            assertNull(bridge.poll());
        } finally {
            bridge.cancel();
        }
    }

    @Test
    void teachesWithoutAGradeOrGuideAndKeepsThePromptAcrossFollowUps() throws Exception {
        var history = new ArrayList<>(List.of(PROMPT));
        for (int size : List.of(1, 3, 5)) {
            var bridge = new TutorBridge(() -> startFixture("teach" + size), 5_000, 5_000);
            try {
                bridge.submit(teachingRequest(history, "两个苹果?"));
                var reply = awaitReply(bridge);
                assertTrue(reply.ok(), reply.error());
                assertNull(reply.turn());
                assertEquals(new TutorBridge.Teaching("Use 两 before 个.", "我要两个苹果。",
                        "Wǒ yào liǎng ge píngguǒ.", "I want two apples.", "Ask for two pears."), reply.teaching());
            } finally {
                bridge.cancel();
            }
            history.add(QUESTION);
            history.add(EXPLANATION);
        }
    }

    @Test
    void rejectsMalformedTeachingRequestsBeforeLaunching() throws Exception {
        var bridge = new TutorBridge(() -> null, 5_000, 5_000);
        String longText = "字".repeat(1001);
        for (var request : List.of(
                new TutorBridge.Request("teach", "", "", null, List.of(PROMPT), "Why?"),
                teachingRequest(List.of(), "Why?"),
                teachingRequest(List.of(QUESTION), "Why?"),
                teachingRequest(List.of(new TutorBridge.Message("assistant", "How many?")), "Why?"),
                teachingRequest(List.of(PROMPT, QUESTION), "Why?"),
                teachingRequest(List.of(PROMPT, EXPLANATION, QUESTION), "Why?"),
                teachingRequest(List.of(PROMPT, QUESTION, EXPLANATION, QUESTION, EXPLANATION, QUESTION, EXPLANATION), "Why?"),
                teachingRequest(List.of(PROMPT, new TutorBridge.Message("user", longText), EXPLANATION), "Why?"),
                teachingRequest(List.of(PROMPT, QUESTION, new TutorBridge.Message("assistant", "a\nb")), "Why?"),
                teachingRequest(List.of(PROMPT), " "),
                teachingRequest(List.of(PROMPT), longText),
                teachingRequest(List.of(PROMPT), "why\u202e?"))) {
            bridge.submit(request);
            assertEquals("invalid", awaitReply(bridge).error());
        }
        bridge.submit(teachingRequest(List.of(PROMPT), "字".repeat(1000)));
        assertEquals("missing", awaitReply(bridge).error());
    }

    @Test
    void refusesGradesAndMalformedTeachingReplies() {
        var request = teachingRequest(List.of(PROMPT), "Why?");
        var turn = new TutorBridge.Request("turn", "saved", "model", MARKET, List.of(PROMPT), "两个苹果");
        assertEquals("invalid", TutorBridge.parseReply(turn, TEACHING).error());
        for (String invalid : List.of(TURN, TEACHING.replace("\"ok\"", "\"turn\":{},\"ok\""),
                TEACHING.replace("\"zh\"", "\"guide\":\"几个\",\"zh\""),
                TEACHING.replace("\"explanation\"", "\"note\""),
                TEACHING.replace("Use 两 before 个.", "a".repeat(181)),
                TEACHING.replace("我要两个苹果。", "No Chinese"),
                TEACHING.replace("我要两个苹果。", "字".repeat(51)),
                TEACHING.replace("Wǒ yào liǎng ge píngguǒ.", "wo yao liang ge pingguo"),
                TEACHING.replace("Wǒ", "ǒ".repeat(221)),
                TEACHING.replace("I want two apples.", "a".repeat(161)),
                TEACHING.replace("I want two apples.", "\\u202e"),
                TEACHING.replace("\"I want two apples.\"", "42"),
                TEACHING.replace("Ask for two pears.", " "),
                TEACHING.replace("Ask for two pears.", "a".repeat(101)))) {
            var reply = TutorBridge.parseReply(request, invalid);
            assertEquals("invalid", reply.error(), invalid);
            assertNull(reply.teaching());
            assertNull(reply.turn());
        }
    }

    private static TutorBridge.Request teachingRequest(List<TutorBridge.Message> history, String answer) {
        return new TutorBridge.Request("teach", "saved", "model", MARKET, history, answer);
    }

    @Test
    void cancelsTheHelperAndAllowsAnotherRequest() throws Exception {
        var process = new AtomicReference<Process>();
        var starts = new AtomicInteger();
        var bridge = new TutorBridge(() -> {
            Process helper = startFixture(starts.incrementAndGet() == 1 ? "wait" : "status");
            process.set(helper);
            return helper;
        }, 5_000, 5_000);

        try {
            bridge.submit(command("status"));
            awaitIdleOrStart(bridge, process);
            Process cancelled = process.get();
            assertNotNull(cancelled);
            bridge.submit(command("login"));
            bridge.cancel();
            assertTrue(cancelled.waitFor(5, TimeUnit.SECONDS));
            awaitIdle(bridge);
            assertEquals(1, starts.get());
            assertNull(bridge.poll());

            bridge.submit(command("status"));
            assertEquals("saved", awaitReply(bridge).active());
        } finally {
            bridge.cancel();
        }
    }

    @Test
    void boundsSlowAndOversizedHelperReplies() throws Exception {
        assertEquals("timeout", runFixture("wait", 300).error());
        assertEquals("invalid", runFixture("overflow", 5_000).error());
        assertEquals("invalid", runFixture("bad-utf8", 5_000).error());
    }

    @Test
    void returnsMissingWhenTheHelperIsUnavailable() throws Exception {
        var bridge = new TutorBridge(() -> null, 5_000, 5_000);
        bridge.submit(command("status"));
        assertEquals("missing", awaitReply(bridge).error());
    }

    @Test
    void parsesOnlyTheExpectedReplyAndKeepsErrorsOpaque() {
        assertEquals("saved", TutorBridge.parseReply(command("status"), STATUS).active());
        assertEquals("invalid", TutorBridge.parseReply(command("models"), STATUS).error());
        assertEquals("invalid", TutorBridge.parseReply(command("status"), STATUS + STATUS).error());
        assertEquals("invalid", TutorBridge.parseReply(command("status"), STATUS.replace("false", "\"false\"")).error());
        assertEquals("invalid", TutorBridge.parseReply(command("status"), STATUS.replace("Mandarin user", "\\u001b")).error());
        assertEquals("invalid", TutorBridge.parseReply(command("status"), STATUS.replace("\"active\":\"saved\"", "\"active\":\"absent\"")).error());
        assertEquals("invalid", TutorBridge.parseReply(command("status"), STATUS.replace('"', '\'')).error());
        assertEquals("network", TutorBridge.parseReply(command("status"),
                "{\"ok\":false,\"error\":\"network\"}").error());
        assertEquals("invalid", TutorBridge.parseReply(command("status"),
                "{\"ok\":false,\"error\":\"sensitive detail\"}").error());
    }

    @Test
    void acceptsOnlyShortChineseGuidesWithoutLosingAnOtherwiseValidTurn() {
        var context = new TutorBridge.Context("buy", "Market", "Buy two apples", "quantity", 0, "");
        var request = new TutorBridge.Request("turn", "saved", "model", context, List.of(), "两个苹果");
        String guided = TURN.replace("\"done\"", "\"guide\":\"还需要别的东西吗\",\"done\"");
        assertEquals("还需要别的东西吗", TutorBridge.parseReply(request, guided).turn().guide());
        assertEquals("", TutorBridge.parseReply(request, guided.replace("false", "true")).turn().guide());
        for (String invalid : List.of("null", "[]", "true", "3", "\"price\"", "\"说\\n数量\"",
                "\"买\\u202e几\"", "\"" + "你".repeat(17) + "\"")) {
            String json = guided.replace("\"还需要别的东西吗\"", invalid);
            assertEquals("", TutorBridge.parseReply(request, json).turn().guide());
        }
        assertEquals("invalid", TutorBridge.parseReply(request, guided.replace("\"note\"", "\"extra\"")).error());
        assertEquals("invalid", TutorBridge.parseReply(request, guided.replace("false", "0")).error());
    }

    @Test
    void rejectsWrongTurnResultsAndUnsafeFields() {
        var context = new TutorBridge.Context("buy", "Market", "Buy two apples", "quantity", 0, "");
        var first = new TutorBridge.Request("turn", "saved", "model", context, List.of(), "");
        var learner = new TutorBridge.Request("turn", "saved", "model", context, List.of(), "两个苹果");
        var starter = TURN.replace("pass", "start").replace("两个苹果", "");

        assertTrue(TutorBridge.parseReply(first, starter).ok());
        assertEquals("invalid", TutorBridge.parseReply(first, TURN).error());
        assertEquals("invalid", TutorBridge.parseReply(learner, starter).error());
        assertEquals("invalid", TutorBridge.parseReply(learner, TURN.replace("quantity", "prices")).error());
        assertEquals("invalid", TutorBridge.parseReply(learner, TURN.replace("还要别的吗？", "你".repeat(51))).error());
        assertEquals("invalid", TutorBridge.parseReply(learner, TURN.replace("false", "0")).error());
    }

    private static TutorBridge.Request command(String action) {
        return new TutorBridge.Request(action, "", "", null, List.of(), "");
    }

    private static TutorBridge.Reply runFixture(String mode, long timeout) throws Exception {
        var bridge = new TutorBridge(() -> startFixture(mode), 5_000, timeout);
        try {
            bridge.submit(command("status"));
            return awaitReply(bridge);
        } finally {
            bridge.cancel();
        }
    }

    private static TutorBridge.Reply awaitReply(TutorBridge bridge) throws InterruptedException {
        awaitIdle(bridge);
        var reply = bridge.poll();
        assertNotNull(reply);
        return reply;
    }

    private static void awaitIdle(TutorBridge bridge) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (bridge.busy() && System.nanoTime() < deadline) {
            Thread.sleep(5);
        }
        assertFalse(bridge.busy());
    }

    private static void awaitIdleOrStart(TutorBridge bridge, AtomicReference<Process> process)
            throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (bridge.busy() && process.get() == null && System.nanoTime() < deadline) {
            Thread.sleep(5);
        }
    }

    private static Process startFixture(String mode) throws IOException {
        Path classes;
        try {
            classes = Path.of(Fixture.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        } catch (URISyntaxException e) {
            throw new IOException(e);
        }
        var java = Path.of(System.getProperty("java.home"), "bin", "java");
        return new ProcessBuilder(java.toString(), "-cp", classes.toString(), Fixture.class.getName(), mode)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start();
    }

    public static class Fixture {
        public static void main(String[] args) throws Exception {
            String request = new String(System.in.readAllBytes(), StandardCharsets.UTF_8);
            switch (args[0]) {
                case "teach1", "teach3", "teach5" -> {
                    int pairs = (Integer.parseInt(args[0].substring(5)) - 1) / 2;
                    String pair = ",{\"role\":\"user\",\"text\":\"Why 两?\"}"
                            + ",{\"role\":\"assistant\",\"text\":\"Use 两 before 个.\"}";
                    if (request.contains("\"guide\"") || !request.contains("\"action\":\"teach\"")
                            || !request.contains("\"answer\":\"两个苹果?\"") || !request.contains("\"scene\":\"buy\"")
                            || !request.contains("\"history\":[{\"role\":\"assistant\",\"text\":\"要几个？\"}"
                            + pair.repeat(pairs) + "]")) {
                        System.exit(2);
                    }
                    System.out.write(TEACHING.getBytes(StandardCharsets.UTF_8));
                }
                case "turn", "guided" -> {
                    if (args[0].equals("guided") ? !request.contains("\"guide\":true") : request.contains("\"guide\"")) {
                        System.exit(2);
                    }
                    if (!request.contains("\"answer\":\"两个苹果\"")
                            || !request.contains("\"history\":[{\"role\":\"assistant\",\"text\":\"要几个？\"}]")) {
                        System.exit(2);
                    }
                    System.out.write(TURN.getBytes(StandardCharsets.UTF_8));
                }
                case "status" -> {
                    if (request.contains("\"guide\"") || !request.contains("\"context\":null")
                            || !request.contains("\"action\":\"status\"")) {
                        System.exit(2);
                    }
                    System.out.write(STATUS.getBytes(StandardCharsets.UTF_8));
                }
                case "wait" -> Thread.sleep(30_000);
                case "overflow" -> System.out.write(new byte[64 * 1024 + 1]);
                case "bad-utf8" -> System.out.write(0xFF);
                default -> System.exit(2);
            }
        }
    }
}
