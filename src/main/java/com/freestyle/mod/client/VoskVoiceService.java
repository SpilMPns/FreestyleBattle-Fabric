package com.freestyle.mod.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.vosk.Model;
import org.vosk.Recognizer;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Optional offline Vosk speech recognition. Models are downloaded only on explicit command. */
public final class VoskVoiceService {
    private static final AudioFormat PCM = new AudioFormat(16_000.0f, 16, 1, true, false);
    private static final Map<String, ModelInfo> MODELS = Map.of(
        "ru", new ModelInfo("vosk-model-small-ru-0.22",
            "https://alphacephei.com/vosk/models/vosk-model-small-ru-0.22.zip",
            "961d5ff98a17f4aa6de69864d0aa71fa5bac682301d2b5d17a3f24c5c99a46d4"),
        "en", new ModelInfo("vosk-model-small-en-us-0.15",
            "https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip",
            "30f26242c4eb449f948e42cb302dd7a686cb29a3423a8367f99ff41780942498")
    );
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "FreestyleBattle-Vosk");
        thread.setDaemon(true);
        return thread;
    });
    private static final Map<String, Model> LOADED = new java.util.concurrent.ConcurrentHashMap<>();
    private static volatile String status = "Vosk не загружен";
    private static volatile String lastTranscript = "";

    private VoskVoiceService() {}

    public static String status() {
        return status;
    }

    /** Latest local transcript; it is never sent anywhere unless the player explicitly submits it. */
    public static String lastTranscript() {
        return lastTranscript;
    }

    public static CompletableFuture<String> loadModel(Path gameDirectory, String language) {
        String lang = normalizeLanguage(language);
        ModelInfo info = MODELS.get(lang);
        if (info == null) return CompletableFuture.failedFuture(
            new IllegalArgumentException("Поддерживаются языки ru и en."));
        return CompletableFuture.supplyAsync(() -> {
            try {
                Model existing = LOADED.get(lang);
                if (existing != null) return "Модель " + lang + " уже загружена.";
                Path root = gameDirectory.resolve("freestyle-voice").resolve("models");
                Path modelPath = root.resolve(info.directory());
                if (!Files.isDirectory(modelPath)) {
                    status = "Загрузка модели " + lang + "…";
                    Files.createDirectories(root);
                    Path archive = root.resolve(info.directory() + ".zip.part");
                    Path staging = root.resolve(info.directory() + ".extracting");
                    download(info, archive);
                    verifySha256(archive, info.sha256());
                    deleteTree(staging);
                    Files.createDirectories(staging);
                    extractSafely(archive, staging);
                    Path extracted = staging.resolve(info.directory());
                    if (!Files.isDirectory(extracted)) {
                        try (var paths = Files.walk(staging, 3)) {
                            extracted = paths.filter(Files::isDirectory)
                                .filter(path -> path.getFileName().toString().equals(info.directory()))
                                .findFirst().orElseThrow(() -> new IOException("В архиве не найдена папка модели."));
                        }
                    }
                    try {
                        Files.move(extracted, modelPath, StandardCopyOption.ATOMIC_MOVE);
                    } catch (AtomicMoveNotSupportedException ignored) {
                        Files.move(extracted, modelPath);
                    }
                    deleteTree(staging);
                    Files.deleteIfExists(archive);
                }
                loadNativeLibraryIfConfigured();
                status = "Инициализация Vosk " + lang + "…";
                Model model = new Model(modelPath.toAbsolutePath().toString());
                LOADED.put(lang, model);
                status = "Модель " + lang + " готова (офлайн).";
                return status;
            } catch (Throwable error) {
                status = "Ошибка Vosk: " + safeMessage(error);
                throw new java.util.concurrent.CompletionException(error);
            }
        }, EXECUTOR);
    }

    public static CompletableFuture<String> recognizeLatest(Path gameDirectory, String language) {
        String lang = normalizeLanguage(language);
        if (!MODELS.containsKey(lang)) return CompletableFuture.failedFuture(
            new IllegalArgumentException("Поддерживаются языки ru и en."));
        return CompletableFuture.supplyAsync(() -> {
            Model model = LOADED.get(lang);
            if (model == null) throw new IllegalStateException("Сначала загрузи модель: /freestylevoice model " + lang);
            try {
                Path recordings = gameDirectory.resolve("freestyle-voice").resolve("recordings");
                if (!Files.isDirectory(recordings)) throw new IOException("Папка записей пока пуста.");
                Path wav;
                try (var files = Files.list(recordings)) {
                    wav = files.filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".wav"))
                        .max(java.util.Comparator.comparingLong(VoskVoiceService::modifiedTime))
                        .orElseThrow(() -> new IOException("WAV-запись не найдена. Сначала запиши голос клавишей R."));
                }
                status = "Распознавание " + wav.getFileName() + "…";
                String transcript = transcribe(model, wav);
                lastTranscript = transcript;
                status = transcript.isBlank() ? "Речь не распознана." : "Распознано: " + transcript;
                return status;
            } catch (Exception error) {
                status = "Ошибка распознавания: " + safeMessage(error);
                throw new java.util.concurrent.CompletionException(error);
            }
        }, EXECUTOR);
    }

    private static String transcribe(Model model, Path wav) throws Exception {
        try (AudioInputStream source = AudioSystem.getAudioInputStream(wav.toFile());
             AudioInputStream pcm = source.getFormat().matches(PCM)
                 ? source : AudioSystem.getAudioInputStream(PCM, source);
             Recognizer recognizer = new Recognizer(model, 16_000.0f)) {
            byte[] buffer = new byte[8_192];
            int count;
            while ((count = pcm.read(buffer)) >= 0) {
                if (count > 0) recognizer.acceptWaveForm(buffer, count);
            }
            JsonObject result = JsonParser.parseString(recognizer.getFinalResult()).getAsJsonObject();
            return result.has("text") ? result.get("text").getAsString() : "";
        }
    }

    private static void download(ModelInfo info, Path target) throws Exception {
        var client = java.net.http.HttpClient.newBuilder()
            .connectTimeout(java.time.Duration.ofSeconds(30)).build();
        var request = java.net.http.HttpRequest.newBuilder(java.net.URI.create(info.url()))
            .timeout(java.time.Duration.ofMinutes(8))
            .header("User-Agent", "FreestyleBattle-Fabric/1.0")
            .GET().build();
        var response = client.send(request, java.net.http.HttpResponse.BodyHandlers.ofFile(target));
        if (response.statusCode() != 200) {
            Files.deleteIfExists(target);
            throw new IOException("Сервер модели ответил HTTP " + response.statusCode());
        }
    }

    private static void verifySha256(Path archive, String expected) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (InputStream input = Files.newInputStream(archive)) {
            byte[] buffer = new byte[64 * 1024];
            int count;
            while ((count = input.read(buffer)) >= 0) if (count > 0) digest.update(buffer, 0, count);
        }
        String actual = HexFormat.of().formatHex(digest.digest());
        if (!actual.equalsIgnoreCase(expected)) {
            Files.deleteIfExists(archive);
            throw new IOException("SHA-256 архива модели не совпал; архив удалён.");
        }
    }

    private static void extractSafely(Path archive, Path destination) throws IOException {
        Path base = destination.toAbsolutePath().normalize();
        long expanded = 0;
        int entries = 0;
        try (java.util.zip.ZipInputStream zip = new java.util.zip.ZipInputStream(Files.newInputStream(archive))) {
            java.util.zip.ZipEntry entry;
            byte[] buffer = new byte[32 * 1024];
            while ((entry = zip.getNextEntry()) != null) {
                if (++entries > 50_000) throw new IOException("Слишком много файлов в архиве модели.");
                Path output = base.resolve(entry.getName()).normalize();
                if (!output.startsWith(base)) throw new IOException("Недопустимый путь внутри ZIP.");
                if (entry.isDirectory()) {
                    Files.createDirectories(output);
                } else {
                    Files.createDirectories(output.getParent());
                    try (var file = Files.newOutputStream(output)) {
                        int count;
                        while ((count = zip.read(buffer)) >= 0) {
                            if (count == 0) continue;
                            expanded += count;
                            if (expanded > 700L * 1024 * 1024) throw new IOException("Распакованная модель слишком велика.");
                            file.write(buffer, 0, count);
                        }
                    }
                }
                zip.closeEntry();
            }
        }
    }

    private static void loadNativeLibraryIfConfigured() {
        String nativePath = System.getenv("FREESTYLE_VOSK_LIBRARY");
        if (nativePath != null && !nativePath.isBlank()) {
            Path library = Path.of(nativePath).toAbsolutePath();
            String existing = System.getProperty("jna.library.path", "");
            String parent = library.getParent().toString();
            System.setProperty("jna.library.path", existing.isBlank()
                ? parent : parent + java.io.File.pathSeparator + existing);
        }
    }

    private static long modifiedTime(Path path) {
        try { return Files.getLastModifiedTime(path).toMillis(); }
        catch (IOException ignored) { return 0L; }
    }

    private static void deleteTree(Path path) throws IOException {
        if (!Files.exists(path)) return;
        try (var paths = Files.walk(path)) {
            for (Path item : paths.sorted(java.util.Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(item);
            }
        }
    }

    private static String normalizeLanguage(String language) {
        return language == null ? "" : language.toLowerCase(Locale.ROOT);
    }

    private static String safeMessage(Throwable error) {
        String message = error.getMessage();
        return message == null || message.isBlank() ? error.getClass().getSimpleName() : message;
    }

    private record ModelInfo(String directory, String url, String sha256) {}
}
