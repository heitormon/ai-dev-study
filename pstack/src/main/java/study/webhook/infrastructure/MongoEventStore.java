package study.webhook.infrastructure;

import com.mongodb.ConnectionString;
import com.mongodb.ErrorCategory;
import com.mongodb.MongoWriteException;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.IndexOptions;
import com.mongodb.client.model.Indexes;
import com.mongodb.client.model.Sorts;
import io.micronaut.context.annotation.Context;
import io.micronaut.context.annotation.Value;
import jakarta.inject.Singleton;
import org.bson.Document;
import study.webhook.domain.DeliveryId;
import study.webhook.domain.DuplicateDeliveryException;
import study.webhook.domain.EventId;
import study.webhook.domain.SourceId;
import study.webhook.domain.StoredEvent;
import study.webhook.port.EventStore;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Context
@Singleton
public class MongoEventStore implements EventStore {

    private final MongoCollection<Document> events;

    public MongoEventStore(MongoClient client, @Value("${mongodb.uri}") String uri) {
        String database = databaseName(uri);
        this.events = client.getDatabase(database).getCollection("events");
        ensureIndexes();
    }

    @Override
    public Optional<StoredEvent> findByDelivery(SourceId source, DeliveryId deliveryId) {
        Document document = events.find(Filters.and(
                Filters.eq("source", source.value()),
                Filters.eq("deliveryId", deliveryId.value())
        )).first();
        return Optional.ofNullable(document).map(MongoEventStore::toDomain);
    }

    @Override
    public Optional<StoredEvent> findById(EventId eventId) {
        Document document = events.find(Filters.eq("_id", eventId.value())).first();
        return Optional.ofNullable(document).map(MongoEventStore::toDomain);
    }

    @Override
    public List<StoredEvent> list() {
        return read(events.find().sort(Sorts.descending("receivedAt")));
    }

    @Override
    public List<StoredEvent> list(SourceId source) {
        return read(events.find(Filters.eq("source", source.value())).sort(Sorts.descending("receivedAt")));
    }

    @Override
    public StoredEvent saveNew(StoredEvent event) {
        StoredEvent stored = persisted(event);
        try {
            events.insertOne(toDocument(stored));
            return stored;
        } catch (MongoWriteException e) {
            if (e.getError().getCategory() != ErrorCategory.DUPLICATE_KEY) {
                throw e;
            }
            throw new DuplicateDeliveryException(event.source(), event.deliveryId());
        }
    }

    private void ensureIndexes() {
        events.createIndex(
                Indexes.ascending("source", "deliveryId"),
                new IndexOptions().unique(true)
        );
        events.createIndex(Indexes.descending("receivedAt"));
        events.createIndex(Indexes.compoundIndex(
                Indexes.ascending("source"),
                Indexes.descending("receivedAt")
        ));
    }

    private static List<StoredEvent> read(Iterable<Document> documents) {
        List<StoredEvent> found = new ArrayList<>();
        for (Document document : documents) {
            found.add(toDomain(document));
        }
        return List.copyOf(found);
    }

    private static StoredEvent persisted(StoredEvent event) {
        Instant receivedAt = Instant.ofEpochMilli(event.receivedAt().toEpochMilli());
        if (receivedAt.equals(event.receivedAt())) {
            return event;
        }
        return new StoredEvent(
                event.id(),
                event.source(),
                event.deliveryId(),
                event.payload(),
                receivedAt
        );
    }

    private static Document toDocument(StoredEvent event) {
        return new Document("_id", event.id())
                .append("source", event.source())
                .append("deliveryId", event.deliveryId())
                .append("payload", toBson(event.payload()))
                .append("receivedAt", Date.from(event.receivedAt()));
    }

    private static StoredEvent toDomain(Document document) {
        Date receivedAt = document.getDate("receivedAt");
        return new StoredEvent(
                document.getString("_id"),
                document.getString("source"),
                document.getString("deliveryId"),
                toMap(document.get("payload", Document.class)),
                Instant.ofEpochMilli(receivedAt.getTime())
        );
    }

    private static Object toBson(Object value) {
        if (value instanceof Map<?, ?> map) {
            Document document = new Document();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                document.append(String.valueOf(entry.getKey()), toBson(entry.getValue()));
            }
            return document;
        }
        if (value instanceof List<?> list) {
            List<Object> converted = new ArrayList<>(list.size());
            for (Object item : list) {
                converted.add(toBson(item));
            }
            return converted;
        }
        return value;
    }

    private static Map<String, Object> toMap(Document document) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : document.entrySet()) {
            map.put(entry.getKey(), toJava(entry.getValue()));
        }
        return map;
    }

    private static Object toJava(Object value) {
        if (value instanceof Document document) {
            return toMap(document);
        }
        if (value instanceof List<?> list) {
            List<Object> converted = new ArrayList<>(list.size());
            for (Object item : list) {
                converted.add(toJava(item));
            }
            return converted;
        }
        return value;
    }

    private static String databaseName(String uri) {
        ConnectionString connection = new ConnectionString(uri);
        String database = connection.getDatabase();
        if (database == null || database.isBlank()) {
            throw new IllegalArgumentException("mongodb.uri must include a database name");
        }
        return database;
    }
}
