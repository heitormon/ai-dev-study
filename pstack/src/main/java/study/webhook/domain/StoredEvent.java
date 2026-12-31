package study.webhook.domain;

import java.time.Instant;
import java.util.Map;

public record StoredEvent(
        String id,
        String source,
        String deliveryId,
        Map<String, Object> payload,
        Instant receivedAt
) {
    public EventId eventId() {
        return EventId.parse(id);
    }

    public SourceId sourceId() {
        return SourceId.parse(source);
    }

    public DeliveryId deliveryKey() {
        return DeliveryId.parse(deliveryId);
    }
}
