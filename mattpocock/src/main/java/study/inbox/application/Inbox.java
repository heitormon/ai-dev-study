package study.inbox.application;

import study.inbox.domain.DeliveryId;
import study.inbox.domain.EventId;
import study.inbox.domain.ReceiveResult;
import study.inbox.domain.SourceId;
import study.inbox.domain.StoredEvent;
import study.inbox.port.EventStore;
import study.inbox.port.RateLimiter;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class Inbox {

    private final EventStore store;
    private final RateLimiter rateLimiter;
    private final Clock clock;

    public Inbox(EventStore store, RateLimiter rateLimiter, Clock clock) {
        this.store = store;
        this.rateLimiter = rateLimiter;
        this.clock = clock;
    }

    public ReceiveResult receive(SourceId source, DeliveryId deliveryId, Map<String, Object> payload) {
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

    public Optional<StoredEvent> find(EventId eventId) {
        return store.findById(eventId);
    }

    public List<StoredEvent> list() {
        return store.list();
    }

    public List<StoredEvent> list(SourceId source) {
        return store.list(source);
    }
}
