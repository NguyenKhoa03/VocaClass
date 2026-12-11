package vn.vocaclass.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/** Client-only configuration; it deliberately does not read the Server's database credentials. */
public final class ClientConfig {
    private ClientConfig() { }

    public static String value(String key, String fallback) {
        String fromEnvironment = System.getenv(key);
        if (fromEnvironment != null && !fromEnvironment.isBlank()) return fromEnvironment.trim();
        return load().getOrDefault(key, fallback);
    }

    public static int integer(String key, int fallback, int min, int max) {
        try {
            int parsed = Integer.parseInt(value(key, Integer.toString(fallback)));
            if (parsed < min || parsed > max) throw new IllegalArgumentException(key + " must be between " + min + " and " + max + ".");
            return parsed;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(key + " must be a number.", exception);
        }
    }

    private static Map<String, String> load() {
        Path path = Path.of("config", "client.env");
        if (!Files.isRegularFile(path)) return Map.of();
        Map<String, String> values = new HashMap<>();
        try {
            for (String line : Files.readAllLines(path)) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#")) continue;
                int separator = trimmed.indexOf('=');
                if (separator > 0) values.put(trimmed.substring(0, separator).trim(), trimmed.substring(separator + 1).trim());
            }
        } catch (IOException exception) {
            throw new IllegalStateException("Cannot read config/client.env.", exception);
        }
        return Map.copyOf(values);
    }
}
