package study.webhook.http;

import io.micronaut.serde.annotation.Serdeable;
import study.webhook.domain.StoredEvent;

import java.time.Instant;
import java.util.Map;

@Serdeable
public record EventResponse(
        String id,
        String source,
        String deliveryId,
        Map<String, Object> payload,
        Instant receivedAt
) {
    public static EventResponse from(StoredEvent event) {
        return new EventResponse(
                event.id(),
                event.source(),
                event.deliveryId(),
                event.payload(),
                event.receivedAt()
        );
    }
}
