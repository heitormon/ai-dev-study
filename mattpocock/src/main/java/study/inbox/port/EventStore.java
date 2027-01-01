package study.inbox.port;

import study.inbox.domain.DeliveryId;
import study.inbox.domain.EventId;
import study.inbox.domain.SourceId;
import study.inbox.domain.StoredEvent;

import java.util.List;
import java.util.Optional;

public interface EventStore {

    Optional<StoredEvent> findByDelivery(SourceId source, DeliveryId deliveryId);

    Optional<StoredEvent> findById(EventId eventId);

    List<StoredEvent> list();

    List<StoredEvent> list(SourceId source);

    StoredEvent saveNew(StoredEvent event);
}
