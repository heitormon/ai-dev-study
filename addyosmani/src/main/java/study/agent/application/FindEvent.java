package study.agent.application;

import study.agent.domain.EventId;
import study.agent.domain.StoredEvent;
import study.agent.port.EventStore;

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
