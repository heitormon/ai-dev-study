package study.agent.port;

import study.agent.domain.DeliveryId;
import study.agent.domain.EventId;
import study.agent.domain.SourceId;
import study.agent.domain.StoredEvent;

import java.util.List;
import java.util.Optional;

public interface EventStore {

    Optional<StoredEvent> findByDelivery(SourceId source, DeliveryId deliveryId);

    Optional<StoredEvent> findById(EventId eventId);

    List<StoredEvent> list();

    List<StoredEvent> list(SourceId source);

    StoredEvent saveNew(StoredEvent event);
}
