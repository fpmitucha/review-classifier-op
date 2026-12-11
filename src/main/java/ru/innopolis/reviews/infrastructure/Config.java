package ru.innopolis.reviews.infrastructure;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;
import java.util.Properties;

public record Config(String host, int port, int threads, int maxTextLength, int maxRequestBytes,
                     Path modelPath, Path auditPath, String modelVersion, double threshold,
                     URI qualityUrl, Duration qualityTimeout) {
    public static Config load(Path path, Map<String, String> env) throws IOException {
        var properties = new Properties();
        try (var reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) { properties.load(reader); }
        for (String key : env.keySet()) {
            if (properties.containsKey(key)) properties.setProperty(key, env.get(key));
        }
        String version = required(properties, "MODEL_VERSION");
        if (!version.matches("[A-Za-z0-9._-]{1,64}")) throw new IllegalArgumentException("Invalid MODEL_VERSION");
        URI endpoint = URI.create(required(properties, "QUALITY_URL"));
        if (!("http".equals(endpoint.getScheme()) || "https".equals(endpoint.getScheme()))
                || endpoint.getHost() == null || endpoint.getUserInfo() != null || endpoint.getFragment() != null) {
            throw new IllegalArgumentException("QUALITY_URL must be an HTTP(S) URL without credentials");
        }
        double threshold = Double.parseDouble(required(properties, "SCORE_THRESHOLD"));
        if (!Double.isFinite(threshold)) throw new IllegalArgumentException("Invalid SCORE_THRESHOLD");
        return new Config(required(properties, "SERVER_HOST"), integer(properties, "SERVER_PORT", 1, 65535),
                integer(properties, "SERVER_THREADS", 1, 128), integer(properties, "MAX_TEXT_LENGTH", 1, 100000),
                integer(properties, "MAX_REQUEST_BYTES", 1, 4000000),
                Path.of(required(properties, "MODEL_PATH")), Path.of(required(properties, "AUDIT_PATH")),
                version, threshold, endpoint, Duration.ofMillis(integer(properties, "QUALITY_TIMEOUT_MS", 1, 30000)));
    }
    private static String required(Properties p, String name) {
        String value = p.getProperty(name);
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Missing setting: " + name);
        return value.strip();
    }
    private static int integer(Properties p, String name, int min, int max) {
        int value = Integer.parseInt(required(p, name));
        if (value < min || value > max) throw new IllegalArgumentException("Invalid setting: " + name);
        return value;
    }
}
