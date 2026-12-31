package study.webhook.infrastructure;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import study.webhook.domain.DeliveryId;
import study.webhook.domain.DuplicateDeliveryException;
import study.webhook.domain.SourceId;
import study.webhook.domain.StoredEvent;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MongoEventStoreTest {

    private MongoClient client;
    private String uri;
    private MongoEventStore store;

    @BeforeEach
    void setUp() {
        String database = "inbox_store_" + UUID.randomUUID().toString().replace("-", "");
        uri = MongoTestSupport.uriFor(database);
        client = MongoClients.create(uri);
        store = new MongoEventStore(client, uri);
    }

    @AfterEach
    void tearDown() {
        client.close();
    }

    @Test
    void savedEventCanBeReadByIdAndDelivery() {
        StoredEvent event = event("github", "d1", "2026-12-31T03:00:00Z");

        store.saveNew(event);

        assertEquals(event, store.findById(event.eventId()).orElseThrow());
        assertEquals(event, store.findByDelivery(SourceId.parse("github"), DeliveryId.parse("d1")).orElseThrow());
    }

    @Test
    void saveNewRejectsASecondInsertForTheSameDelivery() {
        StoredEvent first = event("github", "same", "2026-12-31T03:00:00Z");
        StoredEvent second = event("github", "same", "2026-12-31T03:01:00Z");

        store.saveNew(first);

        assertThrows(DuplicateDeliveryException.class, () -> store.saveNew(second));
        assertEquals(first.id(), store.findByDelivery(SourceId.parse("github"), DeliveryId.parse("same")).orElseThrow().id());
        assertEquals(1, store.list().size());
    }

    @Test
    void aNewStoreStillSeesPreviouslySavedEvents() {
        StoredEvent event = event("github", "d1", "2026-12-31T03:00:00Z");
        store.saveNew(event);

        MongoEventStore rebuilt = new MongoEventStore(client, uri);

        assertEquals(event, rebuilt.findById(event.eventId()).orElseThrow());
        assertEquals(List.of(event), rebuilt.list(SourceId.parse("github")));
    }

    @Test
    void listFiltersBySourceNewestFirst() {
        StoredEvent older = event("github", "a1", "2026-12-31T03:00:00Z");
        StoredEvent newer = event("github", "a2", "2026-12-31T03:01:00Z");
        store.saveNew(older);
        store.saveNew(newer);
        store.saveNew(event("gitlab", "b1", "2026-12-31T03:02:00Z"));

        assertEquals(List.of(newer, older), store.list(SourceId.parse("github")));
        assertTrue(store.list(SourceId.parse("missing")).isEmpty());
    }

    private static StoredEvent event(String source, String deliveryId, String receivedAt) {
        return new StoredEvent(
                UUID.randomUUID().toString(),
                source,
                deliveryId,
                Map.of("delivery", deliveryId),
                Instant.parse(receivedAt)
        );
    }
}
