package ru.innopolis.reviews.application;

import java.util.UUID;
import ru.innopolis.reviews.domain.Review;

public final class RequestValidator {
    private final int maxTextLength;
    public RequestValidator(int maxTextLength) {
        if (maxTextLength < 1) throw new IllegalArgumentException("Positive text limit required");
        this.maxTextLength = maxTextLength;
    }

    public Review validate(String reviewId, String text, Integer rating) {
        UUID id;
        try {
            id = UUID.fromString(reviewId);
            if (!id.toString().equalsIgnoreCase(reviewId)) throw new IllegalArgumentException();
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new InputException("reviewId must be a canonical UUID");
        }
        if (text == null || text.isBlank() || text.codePointCount(0, text.length()) > maxTextLength) {
            throw new InputException("text must be non-blank and within the configured length limit");
        }
        if (rating == null || rating < 1 || rating > 5) {
            throw new InputException("rating must be an integer from 1 to 5");
        }
        return new Review(id, text, rating);
    }
}
