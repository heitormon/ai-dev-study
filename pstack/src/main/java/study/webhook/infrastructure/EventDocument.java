package study.webhook.infrastructure;

import io.micronaut.serde.annotation.Serdeable;
import study.webhook.domain.StoredEvent;

import java.time.Instant;
import java.util.Map;

@Serdeable
record EventDocument(
        String id,
        String source,
        String deliveryId,
        Map<String, Object> payload,
        Instant receivedAt
) {
    static EventDocument from(StoredEvent event) {
        return new EventDocument(
                event.id(),
                event.source(),
                event.deliveryId(),
                event.payload(),
                event.receivedAt()
        );
    }

    StoredEvent toDomain() {
        return new StoredEvent(id, source, deliveryId, payload, receivedAt);
    }
}
