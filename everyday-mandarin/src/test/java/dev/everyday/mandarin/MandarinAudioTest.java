package dev.everyday.mandarin;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MandarinAudioTest {
    private static final String ASSETS = "/assets/everyday_mandarin/";

    @Test
    void eventPathUsesTheExactChineseText() {
        Lesson.Line line = new Lesson.Line("苹果多少钱一个？", "", "");

        assertEquals("voice/01378562fc9c6f03", MandarinAudio.eventPath(line, false));
        assertEquals("voice/01378562fc9c6f03_slow", MandarinAudio.eventPath(line, true));
    }

    @Test
    void listeningTasksAndEverydayPromptsPlayWithoutTheTutor() throws IOException {
        JsonObject events;
        try (InputStreamReader reader = new InputStreamReader(resource("sounds.json"), StandardCharsets.UTF_8)) {
            events = JsonParser.parseReader(reader).getAsJsonObject();
        }
        for (var card : EarCard.load()) {
            assertVoice(events, card.line());
            assertVoice(events, card.reply());
        }
        for (var lesson : Lesson.load()) assertVoice(events, Immersion.cue(lesson.id()));
        for (var key : Recovery.PHRASES) assertVoice(events, Immersion.cue(key));
        for (var key : java.util.List.of("morning", "day", "night")) assertVoice(events, Immersion.cue(key));
        for (WorldEvent event : WorldEvent.values()) {
            for (var line : WorldTurn.thoughts(event)) assertVoice(events, line);
        }
        for (WorldCard card : WorldCard.load()) assertQuestion(events, card);
        for (ActionLesson action : ActionLesson.load()) {
            assertVoice(events, action.line());
            assertVoice(events, action.example());
            assertQuestion(events, action.question());
        }
        for (LocalPractice.Dialogue dialogue : LocalPractice.DIALOGUES.values()) {
            assertVoice(events, dialogue.question());
            assertVoice(events, dialogue.answer());
        }
    }

    @Test
    void everyLessonLineHasNormalAndSlowVorbisClips() throws IOException {
        JsonObject events;
        try (InputStreamReader reader = new InputStreamReader(resource("sounds.json"), StandardCharsets.UTF_8)) {
            events = JsonParser.parseReader(reader).getAsJsonObject();
        }

        for (Lesson lesson : Lesson.load()) {
            assertVoice(events, lesson.example());
            for (Lesson.Turn turn : lesson.turns()) {
                assertVoice(events, turn.speaker());
                for (Lesson.Line choice : turn.choices()) {
                    assertVoice(events, choice);
                }
            }
        }
    }

    private static void assertQuestion(JsonObject events, WorldCard card) throws IOException {
        assertVoice(events, card.prompt());
        assertVoice(events, card.simpler());
        assertVoice(events, card.answer());
    }

    private static void assertVoice(JsonObject events, Lesson.Line line) throws IOException {
        assertClip(events, line, false);
        assertClip(events, line, true);
    }

    private static void assertClip(JsonObject events, Lesson.Line line, boolean slow) throws IOException {
        String path = MandarinAudio.eventPath(line, slow);
        String context = path + " for " + line.zh();
        JsonObject event = events.getAsJsonObject(path);
        assertNotNull(event, "Missing sound event " + context);

        JsonArray sounds = event.getAsJsonArray("sounds");
        assertNotNull(sounds, "Missing sounds for " + context);
        assertEquals(1, sounds.size(), context);
        JsonElement sound = sounds.get(0);
        if (sound.isJsonObject()) {
            JsonObject entry = sound.getAsJsonObject();
            if (entry.has("type")) {
                assertEquals("file", entry.get("type").getAsString(), context);
            }
            if (entry.has("pitch")) {
                assertEquals(1.0, entry.get("pitch").getAsDouble(), context);
            }
            sound = entry.get("name");
        }
        assertNotNull(sound, "Missing file name for " + context);
        assertEquals("everyday_mandarin:" + path, sound.getAsString(), context);

        try (InputStream clip = resource("sounds/" + path + ".ogg")) {
            assertArrayEquals("OggS".getBytes(StandardCharsets.US_ASCII), clip.readNBytes(4), context);
            clip.skipNBytes(22);
            int segmentCount = clip.read();
            assertTrue(segmentCount > 0, "Empty Ogg page for " + context);
            clip.skipNBytes(segmentCount);
            assertEquals(1, clip.read(), "Missing Vorbis identification packet for " + context);
            assertArrayEquals("vorbis".getBytes(StandardCharsets.US_ASCII), clip.readNBytes(6), context);
        }
    }

    private static InputStream resource(String path) {
        InputStream content = MandarinAudioTest.class.getResourceAsStream(ASSETS + path);
        assertNotNull(content, "Missing resource " + ASSETS + path);
        return content;
    }
}
