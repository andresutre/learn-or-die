package dev.everyday.mandarin;

import net.fabricmc.loader.api.FabricLoader;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.TargetDataLine;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

final class SpeakingPractice {
    private static final int PCM_RATE = 16_000;
    private static final int PCM_FRAME_BYTES = 2;
    private static final int MAX_RECORDING_SECONDS = 8;
    private static final int MAX_PCM_BYTES = PCM_RATE * PCM_FRAME_BYTES * MAX_RECORDING_SECONDS;
    private static final int MAX_TRANSCRIPT_BYTES = 4_096;
    private static final long RECOGNITION_TIMEOUT = TimeUnit.SECONDS.toNanos(20);

    private enum Phase {
        OPENING("Opening microphone..."),
        RECORDING("Listening..."),
        FINISHING("Finishing recording..."),
        RECOGNIZING("Recognizing Mandarin..."),
        CANCELLED("");

        private final String status;

        Phase(String status) {
            this.status = status;
        }
    }

    private record Recognizer(Path python, Path script) {
        static Recognizer from(Path gameDir) {
            Path directory = gameDir.toAbsolutePath().resolve("everyday-mandarin");
            return new Recognizer(directory.resolve("voice/Scripts/python.exe"), directory.resolve("recognize.py"));
        }

        boolean installed() {
            return Files.isRegularFile(python) && Files.isRegularFile(script);
        }
    }

    private final class Attempt {
        private volatile Phase phase = Phase.OPENING;
        private final Thread worker = background("Mandarin speaking practice", () -> runAttempt(this));
    }

    private Attempt active;
    private String message = "";
    private String transcript = "";

    synchronized void start() {
        if (active != null) {
            return;
        }
        message = "";
        transcript = "";
        active = new Attempt();
        active.worker.start();
    }

    synchronized void finish() {
        if (recording()) {
            active.phase = Phase.FINISHING;
        }
    }

    synchronized void cancel() {
        message = "";
        transcript = "";
        if (active != null && active.phase != Phase.CANCELLED) {
            active.phase = Phase.CANCELLED;
            active.worker.interrupt();
        }
    }

    synchronized boolean opening() {
        return active != null && active.phase == Phase.OPENING;
    }

    synchronized boolean recording() {
        return active != null && (active.phase == Phase.OPENING || active.phase == Phase.RECORDING);
    }

    synchronized boolean busy() {
        return active != null;
    }

    synchronized String status() {
        return active == null ? message : active.phase.status;
    }

    synchronized String transcript() {
        return transcript;
    }

    private void runAttempt(Attempt attempt) {
        String result = "";
        String outcome = "";
        try {
            Recognizer recognizer = Recognizer.from(FabricLoader.getInstance().getGameDir());
            if (!recognizer.installed()) {
                outcome = "Offline speech recognition unavailable.";
            } else {
                byte[] pcm = capture(attempt);
                if (pcm.length == 0) {
                    outcome = "Record a phrase and try again.";
                } else if (beginRecognition(attempt)) {
                    result = recognize(recognizer, pcm);
                    if (result.isEmpty()) {
                        outcome = "No Mandarin recognized. Try again.";
                    }
                }
            }
        } catch (LineUnavailableException | IllegalArgumentException e) {
            outcome = "Microphone unavailable.";
        } catch (IOException | SecurityException e) {
            outcome = "Speech recognition unavailable. Try again.";
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            complete(attempt, result, outcome);
        }
    }

    private synchronized boolean beginCapture(Attempt attempt) {
        if (attempt.phase != Phase.OPENING) {
            return false;
        }
        attempt.phase = Phase.RECORDING;
        return true;
    }

    private synchronized boolean beginRecognition(Attempt attempt) {
        if (attempt.phase == Phase.CANCELLED) {
            return false;
        }
        attempt.phase = Phase.RECOGNIZING;
        return true;
    }

    private synchronized void complete(Attempt attempt, String result, String outcome) {
        if (attempt.phase != Phase.CANCELLED) {
            transcript = result;
            message = outcome;
        }
        active = null;
    }

    private byte[] capture(Attempt attempt) throws LineUnavailableException, InterruptedException {
        if (attempt.phase != Phase.OPENING) {
            return new byte[0];
        }

        byte[] pcm;
        int length = 0;
        int sampleRate;
        try (TargetDataLine line = openMicrophone()) {
            sampleRate = (int) line.getFormat().getSampleRate();
            pcm = new byte[sampleRate * PCM_FRAME_BYTES * MAX_RECORDING_SECONDS];
            if (!beginCapture(attempt)) {
                return new byte[0];
            }
            line.start();
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(MAX_RECORDING_SECONDS);
            while (attempt.phase == Phase.RECORDING && length < pcm.length && System.nanoTime() - deadline < 0) {
                int available = Math.min(line.available(), pcm.length - length);
                available -= available % PCM_FRAME_BYTES;
                if (available == 0) {
                    Thread.sleep(10);
                } else {
                    int count = line.read(pcm, length, available);
                    if (count <= 0) {
                        break;
                    }
                    length += count;
                }
            }
        }

        if (attempt.phase == Phase.CANCELLED) {
            return new byte[0];
        }
        return sampleRate == PCM_RATE ? Arrays.copyOf(pcm, length) : downsample(pcm, length, sampleRate / PCM_RATE);
    }

    private static TargetDataLine openMicrophone() throws LineUnavailableException {
        try {
            return openMicrophone(PCM_RATE);
        } catch (LineUnavailableException | IllegalArgumentException e) {
            return openMicrophone(48_000);
        }
    }

    private static TargetDataLine openMicrophone(int sampleRate) throws LineUnavailableException {
        AudioFormat format = new AudioFormat(sampleRate, 16, 1, true, false);
        TargetDataLine line = AudioSystem.getTargetDataLine(format);
        try {
            line.open(format);
            return line;
        } catch (LineUnavailableException | RuntimeException e) {
            line.close();
            throw e;
        }
    }

    private static byte[] downsample(byte[] pcm, int length, int ratio) {
        byte[] result = new byte[length / (PCM_FRAME_BYTES * ratio) * PCM_FRAME_BYTES];
        int input = 0;
        for (int output = 0; output < result.length; output += PCM_FRAME_BYTES) {
            int sum = 0;
            for (int sample = 0; sample < ratio; sample++) {
                sum += (pcm[input] & 0xFF) | (pcm[input + 1] << 8);
                input += PCM_FRAME_BYTES;
            }
            int average = sum / ratio;
            result[output] = (byte) average;
            result[output + 1] = (byte) (average >> 8);
        }
        return result;
    }

    static String recognize(Path gameDir, byte[] pcm) throws IOException, InterruptedException {
        return recognize(Recognizer.from(gameDir), pcm);
    }

    private static String recognize(Recognizer recognizer, byte[] pcm) throws IOException, InterruptedException {
        if (pcm.length == 0 || pcm.length > MAX_PCM_BYTES || pcm.length % PCM_FRAME_BYTES != 0) {
            throw new IllegalArgumentException("Expected up to eight seconds of signed 16-bit mono PCM.");
        }
        if (Thread.interrupted()) {
            throw new InterruptedException();
        }

        Process process = new ProcessBuilder(recognizer.python.toString(), "-I", recognizer.script.toString())
                .directory(recognizer.script.getParent().toFile())
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start();
        long deadline = System.nanoTime() + RECOGNITION_TIMEOUT;
        FutureTask<String> io = new FutureTask<>(() -> exchangeAudio(process, pcm));
        Thread shutdown = background("Mandarin recognition shutdown", () -> terminate(process));
        Runtime runtime = Runtime.getRuntime();
        boolean shutdownRegistered = false;
        try {
            runtime.addShutdownHook(shutdown);
            shutdownRegistered = true;
            background("Mandarin recognition audio", io).start();
            if (!process.waitFor(Math.max(0L, deadline - System.nanoTime()), TimeUnit.NANOSECONDS)) {
                throw new TimeoutException();
            }
            if (process.exitValue() != 0) {
                throw new IOException("Offline recognizer exited unsuccessfully.");
            }
            return io.get(Math.max(0L, deadline - System.nanoTime()), TimeUnit.NANOSECONDS);
        } catch (TimeoutException e) {
            throw new IOException("Offline recognition timed out.", e);
        } catch (ExecutionException e) {
            throw new IOException("Offline recognizer returned an invalid response.", e.getCause());
        } finally {
            terminate(process);
            io.cancel(true);
            if (shutdownRegistered) {
                try {
                    runtime.removeShutdownHook(shutdown);
                } catch (IllegalStateException ignored) {
                    // The running shutdown hook already handles the process.
                }
            }
        }
    }

    private static void terminate(Process process) {
        ProcessHandle handle = process.toHandle();
        handle.descendants().forEach(ProcessHandle::destroyForcibly);
        if (handle.isAlive()) {
            handle.destroyForcibly();
        }
    }

    private static String exchangeAudio(Process process, byte[] pcm) throws IOException {
        try (var input = process.getOutputStream()) {
            input.write(pcm);
        }
        try (var output = process.getInputStream()) {
            byte[] bytes = output.readNBytes(MAX_TRANSCRIPT_BYTES + 1);
            if (bytes.length > MAX_TRANSCRIPT_BYTES) {
                throw new IOException("Offline transcript exceeded its size limit.");
            }
            String line = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
            if (line.endsWith("\r\n")) {
                line = line.substring(0, line.length() - 2);
            } else if (line.endsWith("\n")) {
                line = line.substring(0, line.length() - 1);
            }
            if (line.codePoints().anyMatch(SpeakingPractice::invalidTranscriptCharacter)) {
                throw new IOException("Offline transcript must be a single line.");
            }
            return line.codePoints().anyMatch(character -> Character.UnicodeScript.of(character)
                    == Character.UnicodeScript.HAN) ? line.strip() : "";
        }
    }

    private static boolean invalidTranscriptCharacter(int character) {
        int type = Character.getType(character);
        return Character.isISOControl(character) || type == Character.FORMAT
                || type == Character.LINE_SEPARATOR || type == Character.PARAGRAPH_SEPARATOR;
    }

    private static Thread background(String name, Runnable work) {
        Thread thread = new Thread(work, name);
        thread.setDaemon(true);
        return thread;
    }
}
