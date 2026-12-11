package ru.innopolis.reviews.domain;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

public final class WeightedModel implements SentimentModel {
    private static final Pattern WORD = Pattern.compile("\\p{L}+");
    private final Map<String, Double> weights;
    private final double threshold;
    private final String version;

    public WeightedModel(Map<String, Double> weights, double threshold, String version) {
        if (weights.isEmpty() || !Double.isFinite(threshold)
                || weights.values().stream().anyMatch(v -> !Double.isFinite(v))) {
            throw new IllegalArgumentException("Model weights and threshold must be finite");
        }
        this.weights = Map.copyOf(weights);
        this.threshold = threshold;
        this.version = version;
    }

    @Override
    public Prediction classify(String text) {
        String normalized = Normalizer.normalize(text, Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
        var matcher = WORD.matcher(normalized);
        double score = 0;
        while (matcher.find()) {
            score += weights.getOrDefault(matcher.group(), 0.0);
        }
        if (!Double.isFinite(score)) {
            throw new IllegalStateException("Model score is not finite");
        }
        return new Prediction(score > threshold ? "positive" : "negative", score, version);
    }
}
