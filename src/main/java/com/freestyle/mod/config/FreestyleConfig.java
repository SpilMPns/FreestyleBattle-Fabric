package com.freestyle.mod.config;

import com.freestyle.mod.FreestyleMod;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

public final class FreestyleConfig {
    private static final Path FILE = Path.of("config", "freestyle.properties");
    public static boolean peacefulCombat = true;
    public static boolean autoChallenge = false;
    public static boolean loyaltyEnabled = true;
    public static String geminiApiKey = "";
    public static String geminiModel = "gemini-2.5-flash";
    public static int geminiTimeoutSeconds = 45;

    private FreestyleConfig() {}

    public static void load() {
        Properties properties = new Properties();
        try {
            Files.createDirectories(FILE.getParent());
            if (Files.notExists(FILE)) saveDefaults();
            try (InputStream input = Files.newInputStream(FILE)) {
                properties.load(input);
            }
            peacefulCombat = Boolean.parseBoolean(properties.getProperty("peacefulCombat", "true"));
            autoChallenge = Boolean.parseBoolean(properties.getProperty("autoChallenge", "false"));
            loyaltyEnabled = Boolean.parseBoolean(properties.getProperty("loyaltyEnabled", "true"));
            geminiApiKey = properties.getProperty("geminiApiKey", "").trim();
            String model = properties.getProperty("geminiModel", "gemini-2.5-flash").trim();
            geminiModel = model.matches("gemini-[A-Za-z0-9._-]{1,120}") ? model : "gemini-2.5-flash";
            try {
                geminiTimeoutSeconds = Math.max(5, Math.min(120,
                    Integer.parseInt(properties.getProperty("geminiTimeoutSeconds", "45").trim())));
            } catch (NumberFormatException ignored) {
                geminiTimeoutSeconds = 45;
            }
        } catch (IOException exception) {
            FreestyleMod.LOGGER.error("Could not load config {}", FILE, exception);
        }
    }

    private static void saveDefaults() throws IOException {
        Properties defaults = new Properties();
        defaults.setProperty("peacefulCombat", "true");
        defaults.setProperty("autoChallenge", "false");
        defaults.setProperty("loyaltyEnabled", "true");
        defaults.setProperty("geminiApiKey", "");
        defaults.setProperty("geminiModel", "gemini-2.5-flash");
        defaults.setProperty("geminiTimeoutSeconds", "45");
        try (OutputStream output = Files.newOutputStream(FILE)) {
            defaults.store(output, "FreestyleBattle configuration. Keep API keys private.");
        }
    }
}
