package ru.innopolis.reviews.adapters;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.logging.Logger;
import ru.innopolis.reviews.application.ClassificationService;
import ru.innopolis.reviews.application.InputException;
import ru.innopolis.reviews.application.Metrics;

public final class HttpApi implements AutoCloseable {
    private static final Logger LOG = Logger.getLogger(HttpApi.class.getName());
    private static final Set<String> FIELDS = Set.of("reviewId", "text", "rating");
    private final HttpServer server;
    private final ExecutorService executor;
    private final ClassificationService service;
    private final Metrics metrics;
    private final int maxBytes;

    public HttpApi(String host, int port, int threads, int maxBytes,
                   ClassificationService service, Metrics metrics) throws IOException {
        this.service = service;
        this.metrics = metrics;
        this.maxBytes = maxBytes;
        server = HttpServer.create(new InetSocketAddress(host, port), 0);
        executor = Executors.newFixedThreadPool(threads);
        server.setExecutor(executor);
        server.createContext("/", this::handle);
    }
    public void start() { server.start(); }
    public int port() { return server.getAddress().getPort(); }

    private void handle(HttpExchange exchange) throws IOException {
        long start = System.nanoTime();
        int status = 200;
        Object body;
        String path = exchange.getRequestURI().getPath();
        try {
            if (path.equals("/health") || path.equals("/metrics")) {
                if (!exchange.getRequestMethod().equals("GET")) {
                    status = 405;
                    exchange.getResponseHeaders().set("Allow", "GET");
                    body = error("method_not_allowed", "Use GET");
                } else {
                    body = path.equals("/health") ? Map.of("status", "up") : metrics.snapshot();
                }
            } else if (!path.equals("/reviews/classify")) {
                status = 404;
                body = error("not_found", "Unknown endpoint");
            } else if (!exchange.getRequestMethod().equals("POST")) {
                status = 405;
                exchange.getResponseHeaders().set("Allow", "POST");
                body = error("method_not_allowed", "Use POST");
            } else if (!isJson(exchange.getRequestHeaders().getFirst("Content-Type"))) {
                status = 415;
                body = error("unsupported_media_type", "Content-Type must be application/json");
            } else {
                byte[] input = exchange.getRequestBody().readNBytes(maxBytes + 1);
                if (input.length > maxBytes) {
                    status = 413;
                    body = error("payload_too_large", "Request body exceeds the configured limit");
                } else {
                    JsonNode node = Json.MAPPER.readTree(input);
                    validateShape(node);
                    body = service.classify(node.get("reviewId").textValue(),
                            node.get("text").textValue(), node.get("rating").intValue());
                }
            }
        } catch (InputException e) {
            status = 400;
            body = error("invalid_request", e.getMessage());
        } catch (JsonProcessingException e) {
            status = 400;
            body = error("invalid_json", "Request must contain one valid JSON object");
        } catch (RuntimeException e) {
            status = 500;
            body = error("processing_failed", "Processing failed; retry with the same reviewId");
            LOG.warning("Review processing failed: " + e.getClass().getSimpleName());
        }
        try (exchange) {
            byte[] response = Json.MAPPER.writeValueAsBytes(body);
            exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
            exchange.getResponseHeaders().set("Cache-Control", "no-store");
            exchange.sendResponseHeaders(status, response.length);
            exchange.getResponseBody().write(response);
        } finally {
            if (path.equals("/reviews/classify")) metrics.record(status, System.nanoTime() - start);
        }
    }

    private static void validateShape(JsonNode node) {
        if (node == null || !node.isObject() || node.size() != FIELDS.size()
                || !node.hasNonNull("reviewId") || !node.get("reviewId").isTextual()
                || !node.hasNonNull("text") || !node.get("text").isTextual()
                || !node.hasNonNull("rating") || !node.get("rating").isIntegralNumber()
                || !node.get("rating").canConvertToInt()) {
            throw new InputException("Expected exactly reviewId (string), text (string), rating (integer)");
        }
    }
    private static boolean isJson(String type) {
        return type != null && type.split(";", 2)[0].strip().equalsIgnoreCase("application/json");
    }
    private static Map<String, String> error(String code, String message) {
        return Map.of("code", code, "message", message);
    }
    @Override public void close() {
        server.stop(0);
        executor.shutdownNow();
    }
}
