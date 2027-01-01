package study.inbox.application;

import org.junit.jupiter.api.Test;
import study.inbox.domain.DeliveryId;
import study.inbox.domain.EventId;
import study.inbox.domain.ReceiveResult;
import study.inbox.domain.SourceId;
import study.inbox.domain.StoredEvent;
import study.inbox.port.EventStore;
import study.inbox.port.RateLimiter;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

class InboxTest {

    @Test
    void receiveStoresANewDelivery() {
        Inbox inbox = inbox(new MemoryStore(), source -> RateLimiter.Decision.allow());
        ReceiveResult result = inbox.receive(
                SourceId.parse("github"),
                DeliveryId.parse("d1"),
                Map.of("action", "opened")
        );
        ReceiveResult.Accepted accepted = assertInstanceOf(ReceiveResult.Accepted.class, result);
        assertEquals("d1", accepted.event().deliveryId());
        assertEquals("d1", inbox.find(EventId.parse(accepted.event().id())).orElseThrow().deliveryId());
    }

    @Test
    void retryReturnsTheOriginalStoredEventWithoutConsumingRateLimit() {
        CountingLimiter limiter = new CountingLimiter();
        Inbox inbox = inbox(new MemoryStore(), limiter);
        ReceiveResult first = inbox.receive(SourceId.parse("github"), DeliveryId.parse("same"), Map.of("n", 1));
        ReceiveResult retry = inbox.receive(SourceId.parse("github"), DeliveryId.parse("same"), Map.of("n", 1));
        ReceiveResult.Accepted accepted = assertInstanceOf(ReceiveResult.Accepted.class, first);
        ReceiveResult.Retry again = assertInstanceOf(ReceiveResult.Retry.class, retry);
        assertEquals(accepted.event().id(), again.event().id());
        assertEquals(1, limiter.checks);
    }

    private static Inbox inbox(EventStore store, RateLimiter limiter) {
        return new Inbox(store, limiter, Clock.fixed(Instant.parse("2026-12-31T01:00:00Z"), ZoneOffset.UTC));
    }

    private static final class CountingLimiter implements RateLimiter {
        private int checks;

        @Override
        public Decision check(SourceId source) {
            checks++;
            return Decision.allow();
        }
    }

    private static final class MemoryStore implements EventStore {
        private final Map<String, StoredEvent> byId = new LinkedHashMap<>();

        @Override
        public Optional<StoredEvent> findByDelivery(SourceId source, DeliveryId deliveryId) {
            return byId.values().stream()
                    .filter(event -> event.source().equals(source.value()) && event.deliveryId().equals(deliveryId.value()))
                    .findFirst();
        }

        @Override
        public Optional<StoredEvent> findById(EventId eventId) {
            return Optional.ofNullable(byId.get(eventId.value()));
        }

        @Override
        public List<StoredEvent> list() {
            return new ArrayList<>(byId.values());
        }

        @Override
        public List<StoredEvent> list(SourceId source) {
            return byId.values().stream().filter(event -> event.source().equals(source.value())).toList();
        }

        @Override
        public StoredEvent saveNew(StoredEvent event) {
            byId.put(event.id(), event);
            return event;
        }
    }
}
