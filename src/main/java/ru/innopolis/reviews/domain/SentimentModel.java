package ru.innopolis.reviews.domain;

public interface SentimentModel {
    Prediction classify(String text);
}
