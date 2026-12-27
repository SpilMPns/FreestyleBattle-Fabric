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
        } catch (IOException exception) {
            FreestyleMod.LOGGER.error("Could not load config {}", FILE, exception);
        }
    }

    private static void saveDefaults() throws IOException {
        Properties defaults = new Properties();
        defaults.setProperty("peacefulCombat", "true");
        defaults.setProperty("autoChallenge", "false");
        defaults.setProperty("loyaltyEnabled", "true");
        try (OutputStream output = Files.newOutputStream(FILE)) {
            defaults.store(output, "FreestyleBattle configuration");
        }
    }
}
