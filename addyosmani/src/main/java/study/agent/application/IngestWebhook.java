package study.agent.application;

import study.agent.domain.DeliveryId;
import study.agent.domain.EventId;
import study.agent.domain.ReceiveResult;
import study.agent.domain.SourceId;
import study.agent.domain.StoredEvent;
import study.agent.port.EventStore;
import study.agent.port.RateLimiter;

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

    public ReceiveResult execute(SourceId source, DeliveryId deliveryId, Map<String, Object> payload) {
        Optional<StoredEvent> existing = store.findByDelivery(source, deliveryId);
        if (existing.isPresent()) {
            return new ReceiveResult.Retry(existing.get());
        }
        RateLimiter.Decision decision = rateLimiter.check(source);
        if (!decision.allowed()) {
            return new ReceiveResult.RateLimited(source, decision.retryAfter());
        }
        StoredEvent created = new StoredEvent(
                EventId.generate().value(),
                source.value(),
                deliveryId.value(),
                Map.copyOf(payload),
                Instant.now(clock)
        );
        return new ReceiveResult.Accepted(store.saveNew(created));
    }
}
