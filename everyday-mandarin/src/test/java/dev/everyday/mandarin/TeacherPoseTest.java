package dev.everyday.mandarin;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.HashSet;

import static dev.everyday.mandarin.TeacherPose.*;
import static org.junit.jupiter.api.Assertions.*;

class TeacherPoseTest {
    @Test
    void slowFramesSkipToTheCurrentSoundAndSilenceClosesTheMouth() {
        String track = "13321";
        assertEquals(1, MandarinAudio.shapeAt(track, 49));
        assertEquals(3, MandarinAudio.shapeAt(track, 50));
        assertEquals(2, MandarinAudio.shapeAt(track, 188));
        assertEquals(0, MandarinAudio.shapeAt(track, 250));
        assertEquals(0, MandarinAudio.shapeAt("", 10));
    }

    @Test
    void everyVoiceHasItsOwnTimingTrack() {
        JsonObject events = Lesson.read("sounds", JsonObject.class);
        JsonObject tracks = Lesson.read("mouth", JsonObject.class);
        assertEquals(events.keySet(), tracks.keySet());
        for (String event : events.keySet()) {
            String shapes = tracks.get(event).getAsString();
            assertTrue(shapes.matches("[0-3]+"), event);
            assertTrue(shapes.matches(".*[1-3].*"), event);
        }
        var line = ActionLesson.find("chop").line();
        int normal = tracks.get(MandarinAudio.eventPath(line, false)).getAsString().length();
        int slow = tracks.get(MandarinAudio.eventPath(line, true)).getAsString().length();
        assertTrue(slow > normal);
    }

    @ParameterizedTest
    @EnumSource(Teacher.class)
    void allEyeAndMouthCombinationsUseTheSamePose(Teacher teacher) throws IOException {
        var url = getClass().getResource("/assets/everyday_mandarin/" + teacher.texture.getPath());
        assertNotNull(url);
        var image = ImageIO.read(url);
        assertEquals(SHEET_WIDTH, image.getWidth());
        assertEquals(SHEET_HEIGHT, image.getHeight());
        var cells = new HashSet<Integer>();
        for (int phase = 0; phase < PHASES; phase++) {
            for (Eyes eyes : Eyes.values()) {
                for (int mouth = 0; mouth < 4; mouth++) {
                    var pose = new TeacherPose(phase, eyes, mouth);
                    assertTrue(pose.eyesX() >= 0 && pose.eyesX() + WIDTH <= SHEET_WIDTH);
                    assertTrue(pose.mouthX() >= 0 && pose.mouthX() + WIDTH <= SHEET_WIDTH);
                    assertTrue(pose.y() >= 0 && pose.y() + HEIGHT <= SHEET_HEIGHT);
                    assertEquals(eyes.ordinal() - mouth, (pose.eyesX() - pose.mouthX()) / WIDTH);
                    cells.add(pose.y() * SHEET_WIDTH + pose.eyesX());
                }
            }
        }
        assertEquals(PHASES * 4, cells.size());
    }

    @Test
    void blinkAndPraiseCanOverlapSpeechWithoutRestartingTheMotion(@TempDir Path temp) {
        var question = new WorldTurn(ActionLesson.find("chop").question(), true);
        var seen = EnumSet.noneOf(Eyes.class);
        int ticks = 0;
        while (!question.choicesVisible()) {
            assertTrue(question.advance(true));
            var pose = TeacherPose.at(++ticks, question, 2);
            assertEquals(2, pose.mouth());
            seen.add(pose.eyes());
        }
        assertEquals(EnumSet.of(Eyes.OPEN, Eyes.HALF, Eyes.CLOSED), seen);
        question.answer(true, false, true, true, PracticeLog.load(temp.resolve("practice")), 1);
        int winkTicks = 0;
        for (int i = 0; i < 32; i++) {
            assertTrue(question.advance(true));
            var pose = TeacherPose.at(++ticks, question, 1);
            assertEquals(1, pose.mouth());
            if (pose.eyes() == Eyes.WINK) winkTicks++;
        }
        assertTrue(winkTicks > 0 && winkTicks < 12);
        assertEquals(Eyes.OPEN, TeacherPose.at(ticks, question, 0).eyes());
    }
}
