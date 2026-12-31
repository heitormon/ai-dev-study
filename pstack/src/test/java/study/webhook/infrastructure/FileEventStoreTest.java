package study.webhook.infrastructure;

import io.micronaut.json.JsonMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import study.webhook.config.WebhookConfig;
import study.webhook.domain.DeliveryId;
import study.webhook.domain.SourceId;
import study.webhook.domain.StoredEvent;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FileEventStoreTest {

    @TempDir
    Path dataDir;

    @Test
    void savedEventCanBeReadByIdAndDelivery() {
        FileEventStore store = store();
        StoredEvent event = event("github", "d1", "2026-12-31T03:00:00Z");

        store.saveNew(event);

        assertEquals(event, store.findById(event.eventId()).orElseThrow());
        assertEquals(event, store.findByDelivery(SourceId.parse("github"), DeliveryId.parse("d1")).orElseThrow());
    }

    @Test
    void saveNewKeepsTheOriginalEventForTheSameDelivery() {
        FileEventStore store = store();
        StoredEvent first = event("github", "same", "2026-12-31T03:00:00Z");
        StoredEvent second = event("github", "same", "2026-12-31T03:01:00Z");

        store.saveNew(first);
        StoredEvent saved = store.saveNew(second);

        assertEquals(first.id(), saved.id());
        assertEquals(1, store.list().size());
    }

    @Test
    void aNewStoreRebuildsEventsFromDisk() {
        StoredEvent event = event("github", "d1", "2026-12-31T03:00:00Z");
        store().saveNew(event);

        FileEventStore rebuilt = store();

        assertEquals(event, rebuilt.findById(event.eventId()).orElseThrow());
        assertEquals(List.of(event), rebuilt.list(SourceId.parse("github")));
    }

    @Test
    void listFiltersBySourceNewestFirst() {
        FileEventStore store = store();
        StoredEvent older = event("github", "a1", "2026-12-31T03:00:00Z");
        StoredEvent newer = event("github", "a2", "2026-12-31T03:01:00Z");
        store.saveNew(older);
        store.saveNew(newer);
        store.saveNew(event("gitlab", "b1", "2026-12-31T03:02:00Z"));

        assertEquals(List.of(newer, older), store.list(SourceId.parse("github")));
        assertTrue(store.list(SourceId.parse("missing")).isEmpty());
    }

    private FileEventStore store() {
        WebhookConfig config = new WebhookConfig();
        config.setDataDir(dataDir.toString());
        return new FileEventStore(config, JsonMapper.createDefault());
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
