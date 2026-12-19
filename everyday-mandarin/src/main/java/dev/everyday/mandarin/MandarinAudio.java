package dev.everyday.mandarin;

import com.google.gson.reflect.TypeToken;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;

final class MandarinAudio {
    private static final Map<String, String> MOUTH = Lesson.read("mouth",
            new TypeToken<Map<String, String>>() {}.getType());
    private static SoundInstance activeVoice;
    private static boolean played;
    private static String shapes = "";
    private static long startedAt;

    private MandarinAudio() {}

    static void play(Lesson.Line line, boolean slow) {
        stop();
        played = false;
        String path = eventPath(line, slow);
        shapes = MOUTH.getOrDefault(path, "");
        SoundEvent event = SoundEvent.of(new Identifier("everyday_mandarin", path));
        activeVoice = PositionedSoundInstance.master(event, 1.0f, 1.0f);
        MinecraftClient.getInstance().getSoundManager().play(activeVoice);
        startedAt = Util.getMeasuringTimeMs();
    }

    static void tick() {
        if (activeVoice == null || (played && shapes.isEmpty())) return;
        var client = MinecraftClient.getInstance();
        boolean audible = client.options.getSoundVolume(SoundCategory.MASTER) > 0
                && client.getSoundManager().isPlaying(activeVoice);
        if (played && !audible) shapes = "";
        played |= audible;
    }

    static boolean heard() {
        return played;
    }

    static int mouth() {
        return played ? shapeAt(shapes, Util.getMeasuringTimeMs() - startedAt) : 0;
    }

    static int shapeAt(String track, long elapsedMillis) {
        long frame = elapsedMillis / 50;
        return frame < track.length() ? track.charAt((int) frame) - '0' : 0;
    }

    static void stop() {
        shapes = "";
        if (activeVoice != null) {
            MinecraftClient.getInstance().getSoundManager().stop(activeVoice);
            activeVoice = null;
        }
    }

    static String eventPath(Lesson.Line line, boolean slow) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(line.zh().getBytes(StandardCharsets.UTF_8));
            return "voice/" + HexFormat.of().formatHex(hash, 0, 8) + (slow ? "_slow" : "");
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }
}
