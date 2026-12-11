package ru.innopolis.reviews.adapters;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import ru.innopolis.reviews.application.DependencyException;
import ru.innopolis.reviews.application.QualityNotifier;
import ru.innopolis.reviews.application.Result;

public final class HttpQualityNotifier implements QualityNotifier {
    private final HttpClient client;
    private final URI endpoint;
    private final Duration timeout;

    public HttpQualityNotifier(HttpClient client, URI endpoint, Duration timeout) {
        this.client = client;
        this.endpoint = endpoint;
        this.timeout = timeout;
    }

    @Override
    public void send(Result result) {
        try {
            var request = HttpRequest.newBuilder(endpoint).timeout(timeout)
                    .header("Content-Type", "application/json")
                    .header("Idempotency-Key", result.reviewId().toString())
                    .POST(HttpRequest.BodyPublishers.ofByteArray(Json.MAPPER.writeValueAsBytes(result)))
                    .build();
            var response = client.send(request, HttpResponse.BodyHandlers.discarding());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new DependencyException("quality_service_unavailable");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new DependencyException("quality_service_interrupted", e);
        } catch (IOException e) {
            throw new DependencyException("quality_service_unavailable", e);
        }
    }
}
