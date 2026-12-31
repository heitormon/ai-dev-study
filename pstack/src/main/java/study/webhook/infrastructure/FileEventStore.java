package study.webhook.infrastructure;

import io.micronaut.context.annotation.Context;
import io.micronaut.json.JsonMapper;
import jakarta.inject.Singleton;
import study.webhook.config.WebhookConfig;
import study.webhook.domain.DeliveryId;
import study.webhook.domain.EventId;
import study.webhook.domain.SourceId;
import study.webhook.domain.StoredEvent;
import study.webhook.port.EventStore;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

@Context
@Singleton
public class FileEventStore implements EventStore {

    private final Path dataDir;
    private final Path byDeliveryDir;
    private final Path byIdDir;
    private final JsonMapper mapper;
    private final ConcurrentHashMap<String, StoredEvent> byDelivery = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, StoredEvent> byId = new ConcurrentHashMap<>();

    public FileEventStore(WebhookConfig config, JsonMapper mapper) {
        this.dataDir = Path.of(config.getDataDir()).toAbsolutePath().normalize();
        this.byDeliveryDir = dataDir.resolve("by-delivery");
        this.byIdDir = dataDir.resolve("by-id");
        this.mapper = mapper;
        rebuild();
    }

    public Path dataDir() {
        return dataDir;
    }

    @Override
    public synchronized Optional<StoredEvent> findByDelivery(SourceId source, DeliveryId deliveryId) {
        return Optional.ofNullable(byDelivery.get(deliveryKey(source, deliveryId)));
    }

    @Override
    public synchronized Optional<StoredEvent> findById(EventId eventId) {
        return Optional.ofNullable(byId.get(eventId.value()));
    }

    @Override
    public synchronized List<StoredEvent> list() {
        return sorted(byId.values().stream());
    }

    @Override
    public synchronized List<StoredEvent> list(SourceId source) {
        String value = source.value();
        return sorted(byId.values().stream().filter(event -> event.source().equals(value)));
    }

    private static List<StoredEvent> sorted(Stream<StoredEvent> stream) {
        return stream
                .sorted(Comparator.comparing(StoredEvent::receivedAt).reversed())
                .toList();
    }

    @Override
    public synchronized StoredEvent saveNew(StoredEvent event) {
        SourceId source = event.sourceId();
        DeliveryId deliveryId = event.deliveryKey();
        String key = deliveryKey(source, deliveryId);
        StoredEvent existing = byDelivery.get(key);
        if (existing != null) {
            return existing;
        }
        writeEventFiles(event);
        byDelivery.put(key, event);
        byId.put(event.id(), event);
        return event;
    }

    private void rebuild() {
        try {
            Files.createDirectories(byDeliveryDir);
            Files.createDirectories(byIdDir);
            byDelivery.clear();
            byId.clear();
            if (!Files.isDirectory(byDeliveryDir)) {
                return;
            }
            try (Stream<Path> sources = Files.list(byDeliveryDir)) {
                for (Path sourceDir : sources.filter(Files::isDirectory).toList()) {
                    try (Stream<Path> files = Files.list(sourceDir)) {
                        for (Path file : files.filter(path -> path.getFileName().toString().endsWith(".json")).toList()) {
                            StoredEvent event = read(file);
                            byDelivery.put(deliveryKey(event.sourceId(), event.deliveryKey()), event);
                            byId.put(event.id(), event);
                            Path idFile = idPath(event.eventId());
                            if (!Files.exists(idFile)) {
                                writeAtomic(idFile, event);
                            }
                        }
                    }
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("failed to load webhook data from " + dataDir, e);
        }
    }

    private void writeEventFiles(StoredEvent event) {
        writeAtomic(deliveryPath(event.sourceId(), event.deliveryKey()), event);
        writeAtomic(idPath(event.eventId()), event);
    }

    private void writeAtomic(Path target, StoredEvent event) {
        try {
            Files.createDirectories(target.getParent());
            Path temp = target.resolveSibling(target.getFileName() + ".tmp");
            Files.write(temp, mapper.writeValueAsBytes(EventDocument.from(event)));
            try {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("failed to write " + target, e);
        }
    }

    private StoredEvent read(Path file) throws IOException {
        return mapper.readValue(Files.readAllBytes(file), EventDocument.class).toDomain();
    }

    private Path deliveryPath(SourceId source, DeliveryId deliveryId) {
        return byDeliveryDir.resolve(source.value()).resolve(deliveryId.value() + ".json");
    }

    private Path idPath(EventId eventId) {
        return byIdDir.resolve(eventId.value() + ".json");
    }

    private static String deliveryKey(SourceId source, DeliveryId deliveryId) {
        return source.value() + "/" + deliveryId.value();
    }
}
