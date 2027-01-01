package study.agent.domain;

import java.time.Instant;
import java.util.Map;

public record StoredEvent(
        String id,
        String source,
        String deliveryId,
        Map<String, Object> payload,
        Instant receivedAt
) {
}
