package ru.innopolis.reviews;

import static org.junit.jupiter.api.Assertions.*;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import ru.innopolis.reviews.adapters.*;
import ru.innopolis.reviews.application.*;
import ru.innopolis.reviews.infrastructure.Config;

class AdapterTest {
    @TempDir Path temp;

    @ParameterizedTest @ValueSource(strings = {"", "word", "word\tNaN", "word\tInfinity", "word\tbad", "word\t1\nword\t2"})
    void invalidModel(String content) throws IOException {
        Path path = temp.resolve("model.tsv");
        Files.writeString(path, content);
        assertThrows(IOException.class, () -> FileModelLoader.load(path, 0, "v1"));
    }
    @Test void missingModel() {
        assertThrows(IOException.class, () -> FileModelLoader.load(temp.resolve("missing"), 0, "v1"));
    }
    @Test void loadModel() throws IOException {
        Path path = temp.resolve("model.tsv");
        Files.writeString(path, "# model\nхороший\t2\nбрак\t-3\n");
        assertEquals("positive", FileModelLoader.load(path, 0, "fixture").classify("Хороший!").sentiment());
    }
    @Test void concurrentAppendAndRestart() throws Exception {
        Path path = temp.resolve("logs/audit.jsonl");
        var store = new FileAuditStore(path);
        var jobs = new ArrayList<Callable<Void>>();
        for (int i = 0; i < 100; i++) jobs.add(() -> { store.append(record()); return null; });
        try (var pool = Executors.newFixedThreadPool(8)) {
            for (var future : pool.invokeAll(jobs)) future.get();
        }
        new FileAuditStore(path).append(record());
        var lines = Files.readAllLines(path);
        assertEquals(101, lines.size());
        var ids = new java.util.HashSet<String>();
        for (String line : lines) {
            var node = Json.MAPPER.readTree(line);
            assertFalse(node.toString().contains("text"));
            ids.add(node.get("result").get("reviewId").asText());
        }
        assertEquals(101, ids.size());
    }
    @Test void auditFailure() throws IOException {
        Path path = temp.resolve("audit.jsonl");
        var store = new FileAuditStore(path);
        Files.delete(path);
        Files.createDirectory(path);
        assertThrows(DependencyException.class, () -> store.append(record()));
    }
    @Test void configurationOverride() throws IOException {
        var config = Config.load(Path.of("config/application.properties"), Map.of("SERVER_PORT", "9123"));
        assertEquals(9123, config.port());
        assertEquals(5000, config.maxTextLength());
    }
    @Test void configurationRejectsBadValues() {
        assertThrows(IllegalArgumentException.class, () -> Config.load(Path.of("config/application.properties"), Map.of("SERVER_PORT", "0")));
        assertThrows(IllegalArgumentException.class, () -> Config.load(Path.of("config/application.properties"), Map.of("QUALITY_URL", "file:///tmp/x")));
    }
    private AuditRecord record() {
        return new AuditRecord("2026-12-11T12:00:00Z", new Result(UUID.randomUUID(), "positive", 2,
                5, false, "not_required", "fixture"));
    }
}
