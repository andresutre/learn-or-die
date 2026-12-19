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
import java.util.concurrent.atomic.AtomicInteger;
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
    private static final Gson JSON = new Gson();
    private static final int[] SPEAKERS = {3, 5, 7};
    private static final AtomicInteger NEXT_SPEAKER = new AtomicInteger();

    private record Request(String zh, String english, boolean englishFirst, boolean slow, int speaker) {}
    private record Speech(Request request, byte[] pcm) {}

    private static final class SpeechCache {
        private Speech last;
    }

    private enum State {
        PREPARING("Preparing tutor audio...", false),
        PLAYING("Playing tutor audio...", false),
        AUDIBLE("Playing tutor audio...", true),
        FINISHED("", true),
        MUTED("Minecraft sound is muted.", false),
        UNAVAILABLE("Tutor audio is unavailable.", false);

        private final String message;
        private final boolean heard;

        State(String message, boolean heard) {
            this.message = message;
            this.heard = heard;
        }
    }

    private final ReentrantLock playback = new ReentrantLock();
    private final int speaker;
    private Playback active;
    private SpeechCache cache = new SpeechCache();
    private boolean lastHeard;
    private volatile float volume;

    TutorVoice() {
        int preferred = Immersion.speaker();
        speaker = preferred == -1
                ? SPEAKERS[NEXT_SPEAKER.getAndUpdate(index -> (index + 1) % SPEAKERS.length)]
                : preferred;
    }

    void play(String zh, boolean slow) {
        play(new TutorSpeech(zh, "", false), slow);
    }

    void play(TutorSpeech speech, boolean slow) {
        stop();
        lastHeard = false;
        String zh = speech.zh();
        if (zh == null || zh.isBlank() || zh.codePointCount(0, zh.length()) > 50) {
            return;
        }
        String english = speech.english();
        if (english == null || english.isBlank() || english.codePointCount(0, english.length()) > 280) {
            english = "";
        }
        Request request = new Request(zh, english, !english.isEmpty() && speech.englishFirst(), slow, speaker);
        volume = masterVolume();
        active = new Playback(request, cache);
        if (volume > 0) {
            active.worker.start();
        } else {
            active.state = State.MUTED;
        }
    }

    void stop() {
        if (active != null) {
            active.worker.interrupt();
            lastHeard = active.state.heard;
            active = null;
        }
    }

    void close() {
        stop();
        cache = new SpeechCache();
        lastHeard = false;
    }

    boolean heard() {
        return active == null ? lastHeard : active.state.heard;
    }

    boolean unavailable() {
        return active != null && (active.state == State.UNAVAILABLE || active.state == State.MUTED);
    }

    boolean busy() {
        return active != null && switch (active.state) {
            case PREPARING, PLAYING, AUDIBLE -> true;
            case FINISHED, MUTED, UNAVAILABLE -> false;
        };
    }

    String status() {
        if (active == null) {
            return "";
        }
        volume = masterVolume();
        return active.state.message;
    }

    private static float masterVolume() {
        return MinecraftClient.getInstance().options.getSoundVolume(SoundCategory.MASTER);
    }

    private final class Playback {
        private final Thread worker;
        private volatile State state = State.PREPARING;

        private Playback(Request request, SpeechCache sessionCache) {
            worker = daemon("Mandarin tutor audio", () -> run(request, sessionCache));
        }

        private void run(Request request, SpeechCache sessionCache) {
            try {
                playback.lockInterruptibly();
                try {
                    Speech speech = sessionCache.last;
                    if (speech == null || !speech.request().equals(request)) {
                        Path base = FabricLoader.getInstance().getGameDir().resolve("everyday-mandarin");
                        speech = new Speech(request, synthesize(base, request));
                        checkInterrupted();
                        sessionCache.last = speech;
                    }
                    if (volume <= 0) {
                        state = State.MUTED;
                        return;
                    }
                    state = State.PLAYING;
                    playPcm(speech.pcm(), this);
                    if (state.heard) {
                        state = State.FINISHED;
                    } else {
                        state = volume <= 0 ? State.MUTED : State.UNAVAILABLE;
                    }
                } finally {
                    playback.unlock();
                }
            } catch (InterruptedException stopped) {
                Thread.currentThread().interrupt();
            } catch (IOException | ExecutionException | TimeoutException | LineUnavailableException
                     | IllegalArgumentException | IllegalStateException | SecurityException unavailable) {
                state = State.UNAVAILABLE;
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

    private void playPcm(byte[] pcm, Playback attempt) throws IOException, InterruptedException, LineUnavailableException {
        checkInterrupted();
        try (SourceDataLine line = AudioSystem.getSourceDataLine(FORMAT)) {
            line.open(FORMAT, CHUNK_BYTES * 3);
            checkInterrupted();
            line.start();
            long durationMillis = pcm.length * 1000L / BYTES_PER_SECOND;
            long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(durationMillis + 5000);
            byte[] chunk = new byte[CHUNK_BYTES];
            int firstAudibleFrame = -1;
            int offset = 0;
            try {
                while (true) {
                    checkInterrupted();
                    long played = line.getLongFramePosition();
                    if (firstAudibleFrame >= 0 && played > firstAudibleFrame) {
                        attempt.state = State.AUDIBLE;
                    }
                    if (played >= pcm.length / FRAME_BYTES) {
                        break;
                    }
                    if (System.nanoTime() - deadline >= 0) {
                        throw new IOException("Tutor audio playback timed out.");
                    }
                    int count = Math.min(chunk.length, Math.min(line.available(), pcm.length - offset));
                    count -= count % FRAME_BYTES;
                    if (count == 0) {
                        Thread.sleep(10);
                    } else {
                        int firstNonzeroByte = scaleSamples(pcm, offset, chunk, count, volume);
                        int written = line.write(chunk, 0, count);
                        if (firstAudibleFrame < 0 && firstNonzeroByte >= 0 && firstNonzeroByte < written) {
                            firstAudibleFrame = (offset + firstNonzeroByte) / FRAME_BYTES;
                        }
                        offset += written;
                    }
                }
            } finally {
                line.stop();
                line.flush();
            }
        }
    }

    private static int scaleSamples(byte[] pcm, int offset, byte[] chunk, int count, float gain) {
        int firstNonzeroByte = -1;
        for (int i = 0; i < count; i += FRAME_BYTES) {
            int sample = (pcm[offset + i] & 0xFF) | (pcm[offset + i + 1] << 8);
            int scaled = Math.round(sample * gain);
            if (firstNonzeroByte < 0 && scaled != 0) {
                firstNonzeroByte = i;
            }
            chunk[i] = (byte) scaled;
            chunk[i + 1] = (byte) (scaled >> 8);
        }
        return firstNonzeroByte;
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
