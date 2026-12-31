package study.webhook.application;

import study.webhook.domain.EventId;
import study.webhook.port.EventStore;
import study.webhook.domain.StoredEvent;

import java.util.Optional;

public final class FindEvent {

    private final EventStore store;

    public FindEvent(EventStore store) {
        this.store = store;
    }

    public Optional<StoredEvent> execute(EventId eventId) {
        return store.findById(eventId);
    }
}
