package dev.everyday.mandarin;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;

final class MandarinAudio {
    private static SoundInstance activeVoice;

    private MandarinAudio() {}

    static void play(Lesson.Line line, boolean slow) {
        stop();
        SoundEvent event = SoundEvent.of(new Identifier("everyday_mandarin", eventPath(line, slow)));
        activeVoice = PositionedSoundInstance.master(event, 1.0f, 1.0f);
        MinecraftClient.getInstance().getSoundManager().play(activeVoice);
    }

    static void stop() {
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
