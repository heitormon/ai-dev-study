package study.agent.application;

import study.agent.domain.SourceId;
import study.agent.domain.StoredEvent;
import study.agent.port.EventStore;

import java.util.List;

public final class ListEvents {

    private final EventStore store;

    public ListEvents(EventStore store) {
        this.store = store;
    }

    public List<StoredEvent> execute() {
        return store.list();
    }

    public List<StoredEvent> execute(SourceId source) {
        return store.list(source);
    }
}
