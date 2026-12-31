package study.webhook.port;

import study.webhook.domain.DeliveryId;
import study.webhook.domain.EventId;
import study.webhook.domain.SourceId;
import study.webhook.domain.StoredEvent;

import java.util.List;
import java.util.Optional;

public interface EventStore {

    Optional<StoredEvent> findByDelivery(SourceId source, DeliveryId deliveryId);

    Optional<StoredEvent> findById(EventId eventId);

    List<StoredEvent> list();

    List<StoredEvent> list(SourceId source);

    StoredEvent saveNew(StoredEvent event);
}
