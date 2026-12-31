package study.webhook.infrastructure;

import com.mongodb.client.MongoClient;
import io.micronaut.core.async.publisher.Publishers;
import io.micronaut.health.HealthStatus;
import io.micronaut.management.health.indicator.HealthIndicator;
import io.micronaut.management.health.indicator.HealthResult;
import jakarta.inject.Singleton;
import org.bson.Document;
import org.reactivestreams.Publisher;

@Singleton
public class MongoHealthIndicator implements HealthIndicator {

    private final MongoClient client;

    public MongoHealthIndicator(MongoClient client) {
        this.client = client;
    }

    @Override
    public Publisher<HealthResult> getResult() {
        try {
            client.getDatabase("admin").runCommand(new Document("ping", 1));
            return Publishers.just(HealthResult.builder("mongodb").status(HealthStatus.UP).build());
        } catch (RuntimeException e) {
            return Publishers.just(
                    HealthResult.builder("mongodb").status(HealthStatus.DOWN).exception(e).build()
            );
        }
    }
}
