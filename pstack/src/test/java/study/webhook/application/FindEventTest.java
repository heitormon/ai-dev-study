package study.webhook.application;

import org.junit.jupiter.api.Test;
import study.webhook.domain.EventId;
import study.webhook.domain.StoredEvent;
import study.webhook.port.EventStore;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class FindEventTest {

    @Test
    void returnsTheEventTheStoreFinds() {
        EventStore store = mock(EventStore.class);
        StoredEvent event = new StoredEvent(
                UUID.randomUUID().toString(),
                "github",
                "d1",
                Map.of("action", "opened"),
                Instant.parse("2026-12-31T03:00:00Z")
        );
        EventId eventId = event.eventId();
        when(store.findById(eventId)).thenReturn(Optional.of(event));

        Optional<StoredEvent> found = new FindEvent(store).execute(eventId);

        assertEquals(event, found.orElseThrow());
        verify(store).findById(eventId);
    }

    @Test
    void missingIdAsksTheStoreAndReturnsEmpty() {
        EventStore store = mock(EventStore.class);
        EventId eventId = EventId.parse(UUID.randomUUID().toString());
        when(store.findById(eventId)).thenReturn(Optional.empty());

        Optional<StoredEvent> found = new FindEvent(store).execute(eventId);

        assertTrue(found.isEmpty());
        verify(store).findById(eventId);
    }
}
