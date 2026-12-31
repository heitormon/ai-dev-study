package study.webhook.config;

import io.micronaut.context.annotation.Factory;
import jakarta.inject.Singleton;
import study.webhook.application.FindEvent;
import study.webhook.application.IngestWebhook;
import study.webhook.application.ListEvents;
import study.webhook.port.EventStore;
import study.webhook.port.RateLimiter;

import java.time.Clock;

@Factory
public class ApplicationFactory {

    @Singleton
    Clock clock() {
        return Clock.systemUTC();
    }

    @Singleton
    IngestWebhook ingestWebhook(EventStore store, RateLimiter rateLimiter, Clock clock) {
        return new IngestWebhook(store, rateLimiter, clock);
    }

    @Singleton
    FindEvent findEvent(EventStore store) {
        return new FindEvent(store);
    }

    @Singleton
    ListEvents listEvents(EventStore store) {
        return new ListEvents(store);
    }
}
