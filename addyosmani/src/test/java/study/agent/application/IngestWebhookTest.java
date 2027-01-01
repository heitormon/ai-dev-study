package study.agent.application;

import org.junit.jupiter.api.Test;
import study.agent.domain.DeliveryId;
import study.agent.domain.ReceiveResult;
import study.agent.domain.SourceId;
import study.agent.domain.StoredEvent;
import study.agent.port.EventStore;
import study.agent.port.RateLimiter;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

class IngestWebhookTest {

    @Test
    void executeStoresANewDelivery() {
        IngestWebhook ingest = ingest(new MemoryStore(), source -> RateLimiter.Decision.allow());
        ReceiveResult result = ingest.execute(
                SourceId.parse("github"),
                DeliveryId.parse("d1"),
                Map.of("action", "opened")
        );
        ReceiveResult.Accepted accepted = assertInstanceOf(ReceiveResult.Accepted.class, result);
        assertEquals("d1", accepted.event().deliveryId());
    }

    @Test
    void retryReturnsTheOriginalEventWithoutConsumingRateLimit() {
        CountingLimiter limiter = new CountingLimiter();
        IngestWebhook ingest = ingest(new MemoryStore(), limiter);
        ReceiveResult first = ingest.execute(SourceId.parse("github"), DeliveryId.parse("same"), Map.of("n", 1));
        ReceiveResult retry = ingest.execute(SourceId.parse("github"), DeliveryId.parse("same"), Map.of("n", 1));
        ReceiveResult.Accepted accepted = assertInstanceOf(ReceiveResult.Accepted.class, first);
        ReceiveResult.Retry again = assertInstanceOf(ReceiveResult.Retry.class, retry);
        assertEquals(accepted.event().id(), again.event().id());
        assertEquals(1, limiter.checks);
    }

    private static IngestWebhook ingest(EventStore store, RateLimiter limiter) {
        return new IngestWebhook(store, limiter, Clock.fixed(Instant.parse("2026-12-31T01:00:00Z"), ZoneOffset.UTC));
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
        public Optional<StoredEvent> findById(study.agent.domain.EventId eventId) {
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
