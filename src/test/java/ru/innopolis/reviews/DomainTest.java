package ru.innopolis.reviews;

import static org.junit.jupiter.api.Assertions.*;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import ru.innopolis.reviews.application.*;
import ru.innopolis.reviews.domain.*;

class DomainTest {
    private static final String ID = "070d70a0-c489-42a8-88d2-8d85c93c501b";
    private final WeightedModel model = new WeightedModel(Map.of("хороший", 2.0, "брак", -3.0), 0, "test-v1");

    @ParameterizedTest
    @CsvSource({"хороший,positive,2", "брак,negative,-3", "неизвестно,negative,0",
            "ХОРОШИЙ!!!,positive,2", "хороший хороший брак,positive,1"})
    void classification(String text, String expected, double score) {
        var result = model.classify(text);
        assertEquals(expected, result.sentiment());
        assertEquals(score, result.score());
        assertEquals("test-v1", result.modelVersion());
    }

    @Test void thresholdBoundary() {
        assertEquals("negative", new WeightedModel(Map.of("хороший", 2.0), 2, "v1")
                .classify("хороший").sentiment());
    }
    @Test void modelIsImmutable() {
        var weights = new HashMap<>(Map.of("хороший", 2.0));
        var immutable = new WeightedModel(weights, 0, "v1");
        weights.put("хороший", -10.0);
        assertEquals(2, immutable.classify("хороший").score());
    }
    @Test void invalidWeights() {
        assertThrows(IllegalArgumentException.class, () -> new WeightedModel(Map.of("x", Double.NaN), 0, "v1"));
    }

    @ParameterizedTest @NullAndEmptySource @ValueSource(strings = {" ", "\n\t", "123456"})
    void invalidText(String text) {
        assertThrows(InputException.class, () -> new RequestValidator(5).validate(ID, text, 3));
    }
    @Test void unicodeLength() {
        assertDoesNotThrow(() -> new RequestValidator(2).validate(ID, "😀😀", 3));
        assertThrows(InputException.class, () -> new RequestValidator(2).validate(ID, "😀😀😀", 3));
    }
    @ParameterizedTest @ValueSource(ints = {0, 6, -1})
    void invalidRating(int rating) {
        assertThrows(InputException.class, () -> new RequestValidator(5).validate(ID, "ok", rating));
    }
    @Test void missingRating() {
        assertThrows(InputException.class, () -> new RequestValidator(5).validate(ID, "ok", null));
    }
    @ParameterizedTest @NullAndEmptySource @ValueSource(strings = {"abc", "1-1-1-1-1", "+79991234567"})
    void invalidId(String id) {
        assertThrows(InputException.class, () -> new RequestValidator(5).validate(id, "ok", 3));
    }

    @ParameterizedTest @CsvSource({"1,true", "2,true", "3,false", "4,false", "5,false"})
    void criticalByRating(int rating, boolean critical) {
        var sent = new ArrayList<Result>();
        var saved = new ArrayList<AuditRecord>();
        var service = new ClassificationService(new RequestValidator(100), model, saved::add, sent::add,
                Clock.fixed(Instant.parse("2026-12-11T12:00:00Z"), ZoneOffset.UTC));
        Result result = service.classify(ID, "хороший", rating);
        assertEquals(critical, result.critical());
        assertEquals("positive", result.sentiment());
        assertEquals(critical ? 1 : 0, sent.size());
        assertEquals(1, saved.size());
        assertEquals("2026-12-11T12:00:00Z", saved.getFirst().processedAt());
    }
    @Test void failedNotificationIsNotReportedAsSuccess() {
        List<AuditRecord> saved = new ArrayList<>();
        var service = new ClassificationService(new RequestValidator(100), model, saved::add,
                result -> { throw new DependencyException("unavailable"); }, Clock.systemUTC());
        assertThrows(DependencyException.class, () -> service.classify(ID, "брак", 1));
        assertTrue(saved.isEmpty());
    }
    @Test void failedAuditIsNotReportedAsSuccess() {
        var service = new ClassificationService(new RequestValidator(100), model,
                record -> { throw new DependencyException("unavailable"); }, result -> {}, Clock.systemUTC());
        assertThrows(DependencyException.class, () -> service.classify(ID, "хороший", 5));
    }
}
