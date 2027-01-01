package study.inbox.config;

import io.micronaut.context.annotation.Factory;
import jakarta.inject.Singleton;
import study.inbox.application.Inbox;
import study.inbox.port.EventStore;
import study.inbox.port.RateLimiter;

import java.time.Clock;

@Factory
public class InboxFactory {

    @Singleton
    Clock clock() {
        return Clock.systemUTC();
    }

    @Singleton
    Inbox inbox(EventStore store, RateLimiter rateLimiter, Clock clock) {
        return new Inbox(store, rateLimiter, clock);
    }
}
