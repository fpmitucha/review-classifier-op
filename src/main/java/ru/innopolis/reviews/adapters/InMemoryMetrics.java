package ru.innopolis.reviews.adapters;

import java.util.Map;
import java.util.concurrent.atomic.LongAdder;
import ru.innopolis.reviews.application.Metrics;

public final class InMemoryMetrics implements Metrics {
    private final LongAdder requests = new LongAdder();
    private final LongAdder clientErrors = new LongAdder();
    private final LongAdder serverErrors = new LongAdder();
    private final LongAdder duration = new LongAdder();
    @Override public void record(int status, long nanos) {
        requests.increment();
        if (status >= 400 && status < 500) clientErrors.increment();
        if (status >= 500) serverErrors.increment();
        duration.add(nanos);
    }
    @Override public Map<String, Long> snapshot() {
        return Map.of("requests", requests.sum(), "clientErrors", clientErrors.sum(),
                "serverErrors", serverErrors.sum(), "durationNanos", duration.sum());
    }
}
