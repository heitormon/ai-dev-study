package study.webhook.application;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import study.webhook.domain.DeliveryId;
import study.webhook.domain.DuplicateDeliveryException;
import study.webhook.domain.IngestOutcome;
import study.webhook.domain.SourceId;
import study.webhook.domain.StoredEvent;
import study.webhook.port.EventStore;
import study.webhook.port.RateLimiter;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class IngestWebhookTest {

    private static final Instant NOW = Instant.parse("2026-12-31T03:00:00Z");
    private static final SourceId GITHUB = SourceId.parse("github");

    private EventStore store;
    private RateLimiter rateLimiter;
    private IngestWebhook ingest;

    @BeforeEach
    void setUp() {
        store = mock(EventStore.class);
        rateLimiter = mock(RateLimiter.class);
        ingest = new IngestWebhook(store, rateLimiter, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void firstDeliveryLooksUpTheStoreChecksQuotaAndSaves() {
        DeliveryId deliveryId = DeliveryId.parse("d1");
        Map<String, Object> payload = Map.of("action", "opened");
        when(store.findByDelivery(GITHUB, deliveryId)).thenReturn(Optional.empty());
        when(rateLimiter.check(GITHUB)).thenReturn(RateLimiter.Decision.allow());
        when(store.saveNew(any(StoredEvent.class))).thenAnswer(invocation -> invocation.getArgument(0));

        IngestOutcome outcome = ingest.execute(GITHUB, deliveryId, payload);

        IngestOutcome.Accepted accepted = assertInstanceOf(IngestOutcome.Accepted.class, outcome);
        ArgumentCaptor<StoredEvent> saved = ArgumentCaptor.forClass(StoredEvent.class);
        verify(store).findByDelivery(GITHUB, deliveryId);
        verify(rateLimiter).check(GITHUB);
        verify(store).saveNew(saved.capture());
        StoredEvent event = saved.getValue();
        assertEquals("github", event.source());
        assertEquals("d1", event.deliveryId());
        assertEquals("opened", event.payload().get("action"));
        assertEquals(NOW, event.receivedAt());
        assertEquals(event, accepted.event());
    }

    @Test
    void sameDeliveryReturnsTheOriginalEventWithoutSaving() {
        DeliveryId deliveryId = DeliveryId.parse("same");
        StoredEvent existing = event("same");
        when(store.findByDelivery(GITHUB, deliveryId)).thenReturn(Optional.of(existing));

        IngestOutcome outcome = ingest.execute(GITHUB, deliveryId, Map.of("n", 1));

        IngestOutcome.Duplicate duplicate = assertInstanceOf(IngestOutcome.Duplicate.class, outcome);
        assertEquals(existing.id(), duplicate.event().id());
        verify(store).findByDelivery(GITHUB, deliveryId);
        verify(rateLimiter, never()).check(any());
        verify(store, never()).saveNew(any());
    }

    @Test
    void saveConflictPropagatesToTheCaller() {
        DeliveryId deliveryId = DeliveryId.parse("race");
        when(store.findByDelivery(GITHUB, deliveryId)).thenReturn(Optional.empty());
        when(rateLimiter.check(GITHUB)).thenReturn(RateLimiter.Decision.allow());
        when(store.saveNew(any(StoredEvent.class))).thenThrow(new DuplicateDeliveryException("github", "race"));

        assertThrows(
                DuplicateDeliveryException.class,
                () -> ingest.execute(GITHUB, deliveryId, Map.of("n", 1))
        );
        verify(store).findByDelivery(GITHUB, deliveryId);
        verify(store).saveNew(any(StoredEvent.class));
    }

    @Test
    void deniedQuotaReturnsRateLimitedWithoutSaving() {
        DeliveryId deliveryId = DeliveryId.parse("d6");
        when(store.findByDelivery(GITHUB, deliveryId)).thenReturn(Optional.empty());
        when(rateLimiter.check(GITHUB)).thenReturn(RateLimiter.Decision.deny(Duration.ofSeconds(3)));

        IngestOutcome outcome = ingest.execute(GITHUB, deliveryId, Map.of("i", 6));

        IngestOutcome.RateLimited limited = assertInstanceOf(IngestOutcome.RateLimited.class, outcome);
        assertEquals("github", limited.source().value());
        assertEquals(Duration.ofSeconds(3), limited.retryAfter());
        verify(store).findByDelivery(GITHUB, deliveryId);
        verify(rateLimiter).check(GITHUB);
        verify(store, never()).saveNew(any());
    }

    private static StoredEvent event(String deliveryId) {
        return new StoredEvent(
                UUID.randomUUID().toString(),
                "github",
                deliveryId,
                Map.of("n", 1),
                NOW
        );
    }
}
