package study.webhook.application;

import org.junit.jupiter.api.Test;
import study.webhook.domain.SourceId;
import study.webhook.domain.StoredEvent;
import study.webhook.port.EventStore;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ListEventsTest {

    @Test
    void unfilteredListAsksTheStore() {
        EventStore store = mock(EventStore.class);
        List<StoredEvent> events = List.of(event("github", "a1"));
        when(store.list()).thenReturn(events);

        List<StoredEvent> listed = new ListEvents(store).execute();

        assertEquals(events, listed);
        verify(store).list();
    }

    @Test
    void filteredListAsksTheStoreForThatSource() {
        EventStore store = mock(EventStore.class);
        SourceId github = SourceId.parse("github");
        List<StoredEvent> events = List.of(event("github", "a1"));
        when(store.list(github)).thenReturn(events);

        List<StoredEvent> listed = new ListEvents(store).execute(github);

        assertEquals(events, listed);
        verify(store).list(github);
    }

    private static StoredEvent event(String source, String deliveryId) {
        return new StoredEvent(
                UUID.randomUUID().toString(),
                source,
                deliveryId,
                Map.of("delivery", deliveryId),
                Instant.parse("2026-12-31T03:00:00Z")
        );
    }
}
