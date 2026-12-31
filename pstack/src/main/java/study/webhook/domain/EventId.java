package study.webhook.domain;

import java.util.UUID;

public record EventId(String value) {

    public EventId {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("event id is required");
        }
        UUID.fromString(value);
    }

    public static EventId generate() {
        return new EventId(UUID.randomUUID().toString());
    }

    public static EventId parse(String raw) {
        return new EventId(raw);
    }
}
