package ru.innopolis.reviews.application;

import java.time.Clock;
import ru.innopolis.reviews.domain.SentimentModel;

public final class ClassificationService {
    private final RequestValidator validator;
    private final SentimentModel model;
    private final AuditStore audit;
    private final QualityNotifier notifier;
    private final Clock clock;

    public ClassificationService(RequestValidator validator, SentimentModel model,
                                 AuditStore audit, QualityNotifier notifier, Clock clock) {
        this.validator = validator;
        this.model = model;
        this.audit = audit;
        this.notifier = notifier;
        this.clock = clock;
    }

    public Result classify(String reviewId, String text, Integer rating) {
        var review = validator.validate(reviewId, text, rating);
        var prediction = model.classify(review.text());
        boolean critical = review.rating() <= 2;
        var result = new Result(review.reviewId(), prediction.sentiment(), prediction.score(),
                review.rating(), critical, critical ? "sent" : "not_required", prediction.modelVersion());
        if (critical) notifier.send(result);
        audit.append(new AuditRecord(clock.instant().toString(), result));
        return result;
    }
}
