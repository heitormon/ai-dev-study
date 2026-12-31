package study.webhook.infrastructure;

import jakarta.inject.Singleton;
import study.webhook.config.WebhookConfig;
import study.webhook.domain.SourceId;
import study.webhook.port.RateLimiter;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

@Singleton
public class FixedWindowRateLimiter implements RateLimiter {

    private final int maxRequests;
    private final Duration window;
    private final Clock clock;
    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();

    public FixedWindowRateLimiter(WebhookConfig config) {
        this(config, Clock.systemUTC());
    }

    FixedWindowRateLimiter(WebhookConfig config, Clock clock) {
        this.maxRequests = config.getRateLimit().getMaxRequests();
        this.window = config.getRateLimit().getWindow();
        this.clock = clock;
        if (maxRequests < 1) {
            throw new IllegalArgumentException("webhook.rate-limit.max-requests must be at least 1");
        }
        if (window.isZero() || window.isNegative()) {
            throw new IllegalArgumentException("webhook.rate-limit.window must be positive");
        }
    }

    @Override
    public Decision check(SourceId source) {
        Instant now = clock.instant();
        Window current = windows.compute(source.value(), (key, existing) -> {
            if (existing == null || !now.isBefore(existing.startedAt.plus(window))) {
                return new Window(now, 1);
            }
            return new Window(existing.startedAt, existing.count + 1);
        });
        if (current.count <= maxRequests) {
            return Decision.allow();
        }
        Duration retryAfter = Duration.between(now, current.startedAt.plus(window));
        if (retryAfter.isNegative() || retryAfter.isZero()) {
            retryAfter = Duration.ofSeconds(1);
        }
        return Decision.deny(retryAfter);
    }

    private record Window(Instant startedAt, int count) {
    }
}
