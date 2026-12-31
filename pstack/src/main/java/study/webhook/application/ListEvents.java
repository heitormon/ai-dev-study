package study.webhook.application;

import study.webhook.port.EventStore;
import study.webhook.domain.SourceId;
import study.webhook.domain.StoredEvent;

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
