package ru.innopolis.reviews;

import static org.junit.jupiter.api.Assertions.*;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import ru.innopolis.reviews.adapters.*;
import ru.innopolis.reviews.application.*;
import ru.innopolis.reviews.domain.WeightedModel;

class HttpIntegrationTest {
    @TempDir Path temp;
    private HttpServer quality;
    private HttpApi api;
    private HttpClient client;
    private InMemoryMetrics metrics;
    private final AtomicInteger qualityStatus = new AtomicInteger(204);
    private final AtomicInteger delay = new AtomicInteger();
    private final List<String> events = new CopyOnWriteArrayList<>();
    private final List<String> keys = new CopyOnWriteArrayList<>();

    @BeforeEach void start() throws Exception {
        client = HttpClient.newHttpClient();
        quality = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        quality.createContext("/events", exchange -> {
            events.add(new String(exchange.getRequestBody().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
            keys.add(exchange.getRequestHeaders().getFirst("Idempotency-Key"));
            if (delay.get() > 0) {
                try { Thread.sleep(delay.get()); }
                catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            }
            try (exchange) { exchange.sendResponseHeaders(qualityStatus.get(), -1); }
        });
        quality.start();
        var notifier = new HttpQualityNotifier(client,
                URI.create("http://127.0.0.1:" + quality.getAddress().getPort() + "/events"), Duration.ofMillis(200));
        var model = new WeightedModel(Map.of("хороший", 2.0, "брак", -3.0), 0, "test-v1");
        var service = new ClassificationService(new RequestValidator(40), model,
                new FileAuditStore(temp.resolve("audit.jsonl")), notifier, Clock.systemUTC());
        metrics = new InMemoryMetrics();
        api = new HttpApi("127.0.0.1", 0, 8, 1024, service, metrics);
        api.start();
    }
    @AfterEach void stop() {
        if (api != null) api.close();
        if (quality != null) quality.stop(0);
        if (client != null) client.close();
    }

    @Test void successfulRequest() throws Exception {
        var response = send("POST", "/reviews/classify", body("хороший", 5), "application/json");
        assertEquals(200, response.statusCode());
        var json = Json.MAPPER.readTree(response.body());
        assertEquals("positive", json.get("sentiment").asText());
        assertFalse(json.get("critical").asBoolean());
        assertEquals("not_required", json.get("notification").asText());
        assertEquals("application/json; charset=utf-8", response.headers().firstValue("Content-Type").orElseThrow());
        assertTrue(events.isEmpty());
        assertEquals(1, Files.readAllLines(temp.resolve("audit.jsonl")).size());
    }
    @Test void criticalRequestReachesQualityService() throws Exception {
        String request = body("хороший", 2);
        var response = send("POST", "/reviews/classify", request, "application/json; charset=UTF-8");
        assertEquals(200, response.statusCode());
        assertEquals(1, events.size());
        assertEquals(Json.MAPPER.readTree(request).get("reviewId").asText(), keys.getFirst());
        var event = Json.MAPPER.readTree(events.getFirst());
        assertTrue(event.get("critical").asBoolean());
        assertFalse(event.has("text"));
    }
    @ParameterizedTest @ValueSource(strings = {"", "{", "[]", "null", "{}",
            "{\"reviewId\":\"x\",\"text\":\"ok\",\"rating\":5}",
            "{\"reviewId\":null,\"text\":\"ok\",\"rating\":5}",
            "{\"reviewId\":\"070d70a0-c489-42a8-88d2-8d85c93c501b\",\"text\":null,\"rating\":5}",
            "{\"reviewId\":\"070d70a0-c489-42a8-88d2-8d85c93c501b\",\"text\":\"ok\",\"rating\":null}",
            "{\"reviewId\":\"070d70a0-c489-42a8-88d2-8d85c93c501b\",\"text\":\"ok\"}",
            "{\"reviewId\":\"070d70a0-c489-42a8-88d2-8d85c93c501b\",\"text\":\"ok\",\"rating\":2147483648}",
            "{\"reviewId\":\"070d70a0-c489-42a8-88d2-8d85c93c501b\",\"text\":\"ok\",\"rating\":\"5\"}",
            "{\"reviewId\":\"070d70a0-c489-42a8-88d2-8d85c93c501b\",\"text\":\"ok\",\"rating\":1.2}",
            "{\"reviewId\":\"070d70a0-c489-42a8-88d2-8d85c93c501b\",\"text\":\"ok\",\"rating\":5,\"extra\":true}",
            "{\"reviewId\":\"070d70a0-c489-42a8-88d2-8d85c93c501b\",\"text\":\"ok\",\"rating\":1,\"rating\":5}"})
    void malformedRequests(String input) throws Exception {
        var response = send("POST", "/reviews/classify", input, "application/json");
        assertEquals(400, response.statusCode());
        assertTrue(Json.MAPPER.readTree(response.body()).has("code"));
        assertTrue(events.isEmpty());
        assertEquals(0, Files.size(temp.resolve("audit.jsonl")));
    }
    @Test void rejectsTrailingJson() throws Exception {
        assertEquals(400, send("POST", "/reviews/classify", body("хороший", 5) + " {}", "application/json").statusCode());
    }
    @Test void rejectsLongTextAndLargeBody() throws Exception {
        assertEquals(400, send("POST", "/reviews/classify", body("a".repeat(41), 5), "application/json").statusCode());
        assertEquals(413, send("POST", "/reviews/classify", body("a".repeat(1025), 5), "application/json").statusCode());
    }
    @Test void routingAndContentType() throws Exception {
        assertEquals(415, send("POST", "/reviews/classify", body("хороший", 5), "text/plain").statusCode());
        var wrongMethod = send("GET", "/reviews/classify", "", "application/json");
        assertEquals(405, wrongMethod.statusCode());
        assertEquals("POST", wrongMethod.headers().firstValue("Allow").orElseThrow());
        assertEquals(404, send("POST", "/missing", "", "application/json").statusCode());
        for (String endpoint : List.of("/health", "/metrics")) {
            var response = send("POST", endpoint, "", "application/json");
            assertEquals(405, response.statusCode());
            assertEquals("GET", response.headers().firstValue("Allow").orElseThrow());
        }
        assertEquals(200, send("GET", "/health", "", "application/json").statusCode());
    }
    @Test void dependencyFailureAndRecovery() throws Exception {
        qualityStatus.set(503);
        assertEquals(500, send("POST", "/reviews/classify", body("брак", 1), "application/json").statusCode());
        assertEquals(0, Files.size(temp.resolve("audit.jsonl")));
        qualityStatus.set(204);
        assertEquals(200, send("POST", "/reviews/classify", body("брак", 1), "application/json").statusCode());
    }
    @Test void qualityTimeout() throws Exception {
        delay.set(500);
        assertEquals(500, send("POST", "/reviews/classify", body("брак", 1), "application/json").statusCode());
    }
    @Test void noRawTextInAuditOrErrorsOrLogs() throws Exception {
        String privateText = "PRIVATE-INPUT-SENTINEL";
        var messages = new CopyOnWriteArrayList<String>();
        var logger = Logger.getLogger(HttpApi.class.getName());
        var handler = new Handler() {
            @Override public void publish(LogRecord record) { messages.add(record.getMessage()); }
            @Override public void flush() {}
            @Override public void close() {}
        };
        logger.addHandler(handler);
        try {
            assertEquals(200, send("POST", "/reviews/classify", body(privateText, 5), "application/json").statusCode());
            qualityStatus.set(500);
            var failure = send("POST", "/reviews/classify", body(privateText, 1), "application/json");
            assertEquals(500, failure.statusCode());
            assertFalse(failure.body().contains(privateText));
            assertFalse(Files.readString(temp.resolve("audit.jsonl")).contains(privateText));
            assertTrue(events.stream().noneMatch(s -> s.contains(privateText)));
            assertTrue(messages.stream().noneMatch(s -> s.contains(privateText)));
        } finally { logger.removeHandler(handler); }
    }
    @Test void concurrentRequestsAndMetrics() throws Exception {
        var jobs = new ArrayList<Callable<Integer>>();
        for (int i = 0; i < 80; i++) jobs.add(() -> send("POST", "/reviews/classify", body("хороший", 5), "application/json").statusCode());
        try (var pool = Executors.newFixedThreadPool(8)) {
            for (var future : pool.invokeAll(jobs)) assertEquals(200, future.get());
        }
        var lines = Files.readAllLines(temp.resolve("audit.jsonl"));
        assertEquals(80, lines.size());
        for (String line : lines) assertNotNull(Json.MAPPER.readTree(line).get("result"));
        var response = send("GET", "/metrics", "", "application/json");
        assertEquals(200, response.statusCode());
        var counts = Json.MAPPER.readTree(response.body());
        assertEquals(80, counts.get("requests").asLong());
        assertEquals(0, counts.get("serverErrors").asLong());
    }

    private String body(String text, int rating) throws Exception {
        return Json.MAPPER.writeValueAsString(Map.of("reviewId", UUID.randomUUID().toString(), "text", text, "rating", rating));
    }
    private HttpResponse<String> send(String method, String path, String content, String type) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + api.port() + path))
                .timeout(Duration.ofSeconds(5)).header("Content-Type", type)
                .method(method, HttpRequest.BodyPublishers.ofString(content)).build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
