package ru.innopolis.reviews.domain;

public record Prediction(String sentiment, double score, String modelVersion) {}
