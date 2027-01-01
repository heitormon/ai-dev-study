package study.agent.config;

import io.micronaut.context.annotation.Factory;
import jakarta.inject.Singleton;
import study.agent.application.FindEvent;
import study.agent.application.IngestWebhook;
import study.agent.application.ListEvents;
import study.agent.port.EventStore;
import study.agent.port.RateLimiter;

import java.time.Clock;

@Factory
public class InboxFactory {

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
