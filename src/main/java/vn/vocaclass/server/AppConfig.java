package vn.vocaclass.server;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

public final class AppConfig {
    private AppConfig() { }

    public static String value(String key, String fallback) {
        String environment = System.getenv(key);
        if (environment != null && !environment.isBlank()) return environment.trim();
        return loadFile().getOrDefault(key, fallback);
    }

    public static int integer(String key, int fallback, int minimum, int maximum) {
        try {
            int value = Integer.parseInt(value(key, Integer.toString(fallback)));
            if (value < minimum || value > maximum) throw new IllegalArgumentException(key + " must be between " + minimum + " and " + maximum + ".");
            return value;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(key + " must be a number.", exception);
        }
    }

    private static Map<String, String> loadFile() {
        Path path = Path.of("config", "server.env");
        if (!Files.isRegularFile(path)) return Map.of();
        Map<String, String> values = new HashMap<>();
        try {
            for (String line : Files.readAllLines(path)) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#")) continue;
                int split = trimmed.indexOf('=');
                if (split <= 0) continue;
                values.put(trimmed.substring(0, split).trim(), trimmed.substring(split + 1).trim());
            }
        } catch (IOException exception) {
            throw new IllegalStateException("Không đọc được config/server.env.", exception);
        }
        return Map.copyOf(values);
    }
}
