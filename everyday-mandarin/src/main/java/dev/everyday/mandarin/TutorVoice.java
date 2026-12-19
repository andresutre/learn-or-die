package dev.everyday.mandarin;

import com.google.gson.Gson;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.locks.ReentrantLock;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.SourceDataLine;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.sound.SoundCategory;

final class TutorVoice {
    private static final AudioFormat FORMAT = new AudioFormat(24_000, 16, 1, true, false);
    private static final int FRAME_BYTES = FORMAT.getFrameSize();
    private static final int BYTES_PER_SECOND = 24_000 * FRAME_BYTES;
    private static final int MAX_BYTES = 45 * BYTES_PER_SECOND;
    private static final int CHUNK_BYTES = BYTES_PER_SECOND / 50;
    private static final String UNAVAILABLE = "Tutor audio is unavailable.";
    private static final Gson JSON = new Gson();

    private record Request(String zh, boolean slow) {}

    private final ReentrantLock playback = new ReentrantLock();
    private Playback active;
    private volatile float volume;

    void play(String zh, boolean slow) {
        stop();
        if (zh == null || zh.isBlank() || zh.codePointCount(0, zh.length()) > 50) {
            return;
        }
        volume = masterVolume();
        active = new Playback(new Request(zh, slow));
        if (volume > 0) {
            active.worker.start();
        } else {
            active.status = "Minecraft sound is muted.";
        }
    }

    void stop() {
        if (active != null) {
            active.worker.interrupt();
            active = null;
        }
    }

    String status() {
        if (active == null) {
            return "";
        }
        volume = masterVolume();
        return active.status;
    }

    private static float masterVolume() {
        return MinecraftClient.getInstance().options.getSoundVolume(SoundCategory.MASTER);
    }

    private final class Playback {
        private final Thread worker;
        private volatile String status = "Preparing tutor audio...";

        private Playback(Request request) {
            worker = daemon("Mandarin tutor audio", () -> run(request));
        }

        private void run(Request request) {
            try {
                playback.lockInterruptibly();
                try {
                    Path base = FabricLoader.getInstance().getGameDir().resolve("everyday-mandarin");
                    byte[] pcm = synthesize(base, request);
                    status = "Playing tutor audio...";
                    playPcm(pcm);
                    status = "";
                } finally {
                    playback.unlock();
                }
            } catch (InterruptedException stopped) {
                Thread.currentThread().interrupt();
            } catch (IOException | ExecutionException | TimeoutException | LineUnavailableException
                     | IllegalArgumentException | IllegalStateException | SecurityException unavailable) {
                status = UNAVAILABLE;
            }
        }
    }

    private static byte[] synthesize(Path base, Request request)
            throws IOException, InterruptedException, ExecutionException, TimeoutException {
        Path python = base.resolve("voice/Scripts/python.exe").toAbsolutePath();
        Path script = base.resolve("tutor/say.py").toAbsolutePath();
        if (!Files.isRegularFile(python) || !Files.isRegularFile(script)) {
            throw new IOException("Tutor speech helper is missing.");
        }
        Process process = new ProcessBuilder(python.toString(), "-I", "-B", script.toString())
                .directory(script.getParent().toFile())
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start();
        FutureTask<byte[]> exchange = new FutureTask<>(() -> {
            try (var input = process.getOutputStream()) {
                input.write(JSON.toJson(request).getBytes(StandardCharsets.UTF_8));
            }
            try (var output = process.getInputStream()) {
                return output.readNBytes(MAX_BYTES + FRAME_BYTES);
            }
        });
        Thread shutdown = new Thread(() -> terminate(process), "Mandarin tutor audio shutdown");
        Runtime runtime = Runtime.getRuntime();
        boolean registered = false;
        try {
            runtime.addShutdownHook(shutdown);
            registered = true;
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(60);
            daemon("Mandarin tutor speech helper", exchange).start();
            byte[] pcm = exchange.get(deadline - System.nanoTime(), TimeUnit.NANOSECONDS);
            if (pcm.length == 0 || pcm.length > MAX_BYTES || pcm.length % FRAME_BYTES != 0) {
                throw new IOException("Tutor audio has an invalid length.");
            }
            if (!process.waitFor(Math.max(0L, deadline - System.nanoTime()), TimeUnit.NANOSECONDS)) {
                throw new TimeoutException();
            }
            if (process.exitValue() != 0) {
                throw new IOException("Tutor speech helper failed.");
            }
            return pcm;
        } finally {
            terminate(process);
            exchange.cancel(true);
            if (registered) {
                try {
                    runtime.removeShutdownHook(shutdown);
                } catch (IllegalStateException shuttingDown) {
                }
            }
        }
    }

    private void playPcm(byte[] pcm) throws IOException, InterruptedException, LineUnavailableException {
        checkInterrupted();
        try (SourceDataLine line = AudioSystem.getSourceDataLine(FORMAT)) {
            line.open(FORMAT, CHUNK_BYTES * 3);
            checkInterrupted();
            line.start();
            long durationMillis = pcm.length * 1000L / BYTES_PER_SECOND;
            long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(durationMillis + 5000);
            byte[] chunk = new byte[CHUNK_BYTES];
            int offset = 0;
            try {
                while (line.getLongFramePosition() < pcm.length / FRAME_BYTES) {
                    checkInterrupted();
                    if (System.nanoTime() - deadline >= 0) {
                        throw new IOException("Tutor audio playback timed out.");
                    }
                    int count = Math.min(chunk.length, Math.min(line.available(), pcm.length - offset));
                    count -= count % FRAME_BYTES;
                    if (count == 0) {
                        Thread.sleep(10);
                    } else {
                        scaleSamples(pcm, offset, chunk, count, volume);
                        offset += line.write(chunk, 0, count);
                    }
                }
            } finally {
                line.stop();
                line.flush();
            }
        }
    }

    private static void scaleSamples(byte[] pcm, int offset, byte[] chunk, int count, float gain) {
        for (int i = 0; i < count; i += FRAME_BYTES) {
            int sample = (pcm[offset + i] & 0xFF) | (pcm[offset + i + 1] << 8);
            int scaled = Math.round(sample * gain);
            chunk[i] = (byte) scaled;
            chunk[i + 1] = (byte) (scaled >> 8);
        }
    }

    private static void checkInterrupted() throws InterruptedException {
        if (Thread.interrupted()) {
            throw new InterruptedException();
        }
    }

    private static void terminate(Process process) {
        process.toHandle().descendants().forEach(ProcessHandle::destroyForcibly);
        if (process.isAlive()) {
            process.destroyForcibly();
        }
    }

    private static Thread daemon(String name, Runnable work) {
        Thread thread = new Thread(work, name);
        thread.setDaemon(true);
        return thread;
    }
}
