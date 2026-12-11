package ru.innopolis.reviews.application;

import java.util.UUID;

public record Result(UUID reviewId, String sentiment, double score, int rating,
                     boolean critical, String notification, String modelVersion) {}
