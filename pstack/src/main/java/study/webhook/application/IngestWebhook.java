package study.webhook.application;

import study.webhook.domain.DeliveryId;
import study.webhook.domain.EventId;
import study.webhook.domain.IngestOutcome;
import study.webhook.port.EventStore;
import study.webhook.port.RateLimiter;
import study.webhook.domain.SourceId;
import study.webhook.domain.StoredEvent;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;

public final class IngestWebhook {

    private final EventStore store;
    private final RateLimiter rateLimiter;
    private final Clock clock;

    public IngestWebhook(EventStore store, RateLimiter rateLimiter, Clock clock) {
        this.store = store;
        this.rateLimiter = rateLimiter;
        this.clock = clock;
    }

    public IngestOutcome execute(SourceId source, DeliveryId deliveryId, Map<String, Object> payload) {
        Optional<StoredEvent> existing = store.findByDelivery(source, deliveryId);
        if (existing.isPresent()) {
            return new IngestOutcome.Duplicate(existing.get());
        }
        RateLimiter.Decision decision = rateLimiter.check(source);
        if (!decision.allowed()) {
            return new IngestOutcome.RateLimited(source, decision.retryAfter());
        }
        StoredEvent created = new StoredEvent(
                EventId.generate().value(),
                source.value(),
                deliveryId.value(),
                Map.copyOf(payload),
                Instant.now(clock)
        );
        StoredEvent saved = store.saveNew(created);
        if (!saved.id().equals(created.id())) {
            return new IngestOutcome.Duplicate(saved);
        }
        return new IngestOutcome.Accepted(saved);
    }
}
