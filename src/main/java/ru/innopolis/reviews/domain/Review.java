package ru.innopolis.reviews.domain;

import java.util.UUID;

public record Review(UUID reviewId, String text, int rating) {}
