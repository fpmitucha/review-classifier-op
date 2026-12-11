package ru.innopolis.reviews.application;

import java.util.Map;

public interface Metrics {
    void record(int status, long nanos);
    Map<String, Long> snapshot();
}
