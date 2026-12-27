package com.freestyle.mod.client;

import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.TargetDataLine;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Explicit, local-only microphone recorder. It never uploads audio.
 * Recording is started only by a direct player action and is capped at 30 seconds.
 */
public final class MicRecorder {
    public static final int MAX_SECONDS = 30;
    private static final AudioFormat FORMAT = new AudioFormat(16_000.0f, 16, 1, true, false);
    private static volatile boolean recording;
    private static volatile String status = "Микрофон выключен";
    private static volatile Path lastRecording;
    private static TargetDataLine line;
    private static Thread worker;

    private MicRecorder() {}

    public static synchronized boolean start(Path gameDirectory) {
        if (recording) return false;
        try {
            DataLine.Info info = new DataLine.Info(TargetDataLine.class, FORMAT);
            if (!AudioSystem.isLineSupported(info)) {
                status = "Микрофон недоступен: формат 16 кГц не поддерживается";
                return false;
            }
            line = (TargetDataLine) AudioSystem.getLine(info);
            line.open(FORMAT, 3_200);
            line.start();
            recording = true;
            status = "ИДЁТ ЗАПИСЬ МИКРОФОНА";
            Path outputDirectory = gameDirectory.resolve("freestyle-voice").resolve("recordings");
            worker = new Thread(() -> capture(outputDirectory), "FreestyleBattle-MicRecorder");
            worker.setDaemon(true);
            worker.start();
            return true;
        } catch (Exception exception) {
            recording = false;
            status = "Ошибка микрофона: " + safeMessage(exception);
            closeLine();
            return false;
        }
    }

    public static synchronized boolean stop() {
        if (!recording) return false;
        recording = false;
        status = "Сохранение записи…";
        closeLine();
        return true;
    }

    public static boolean isRecording() {
        return recording;
    }

    public static String status() {
        return status;
    }

    public static Path lastRecording() {
        return lastRecording;
    }

    private static void capture(Path outputDirectory) {
        ByteArrayOutputStream audio = new ByteArrayOutputStream();
        byte[] buffer = new byte[4_096];
        long deadline = System.nanoTime() + MAX_SECONDS * 1_000_000_000L;
        try {
            while (recording && System.nanoTime() < deadline) {
                TargetDataLine activeLine = line;
                if (activeLine == null) break;
                int count;
                try {
                    count = activeLine.read(buffer, 0, buffer.length);
                } catch (IllegalStateException exception) {
                    break;
                }
                if (count > 0) audio.write(buffer, 0, count);
            }
            recording = false;
            Files.createDirectories(outputDirectory);
            String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
            Path target = outputDirectory.resolve("freestyle-" + stamp + ".wav");
            byte[] pcm = audio.toByteArray();
            try (ByteArrayInputStream input = new ByteArrayInputStream(pcm);
                 javax.sound.sampled.AudioInputStream stream =
                     new javax.sound.sampled.AudioInputStream(input, FORMAT, pcm.length / FORMAT.getFrameSize())) {
                AudioSystem.write(stream, AudioFileFormat.Type.WAVE, target.toFile());
            }
            lastRecording = target;
            status = "Запись сохранена: " + target.getFileName();
        } catch (IOException | IllegalArgumentException exception) {
            status = "Не удалось сохранить WAV: " + safeMessage(exception);
        } finally {
            synchronized (MicRecorder.class) {
                closeLine();
                worker = null;
            }
        }
    }

    private static synchronized void closeLine() {
        if (line != null) {
            try { line.stop(); } catch (Exception ignored) {}
            try { line.close(); } catch (Exception ignored) {}
            line = null;
        }
    }

    private static String safeMessage(Exception exception) {
        String message = exception.getMessage();
        return message == null || message.isBlank() ? exception.getClass().getSimpleName() : message;
    }
}
