package study.webhook.infrastructure;

import org.junit.jupiter.api.Test;
import study.webhook.config.WebhookConfig;
import study.webhook.domain.SourceId;
import study.webhook.port.RateLimiter;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FixedWindowRateLimiterTest {

    @Test
    void sixthCheckInTheWindowIsDenied() {
        FixedWindowRateLimiter limiter = limiter(ClockStart.NOW);

        for (int i = 0; i < 5; i++) {
            assertTrue(limiter.check(SourceId.parse("github")).allowed());
        }

        RateLimiter.Decision denied = limiter.check(SourceId.parse("github"));
        assertFalse(denied.allowed());
        assertTrue(denied.retryAfter().toSeconds() >= 1);
    }

    @Test
    void aNewWindowAllowsTrafficAgain() {
        MutableClock clock = new MutableClock(ClockStart.NOW);
        FixedWindowRateLimiter limiter = limiter(clock);

        for (int i = 0; i < 5; i++) {
            limiter.check(SourceId.parse("github"));
        }
        assertFalse(limiter.check(SourceId.parse("github")).allowed());

        clock.advance(Duration.ofSeconds(10));

        assertTrue(limiter.check(SourceId.parse("github")).allowed());
    }

    private static FixedWindowRateLimiter limiter(MutableClock clock) {
        WebhookConfig config = new WebhookConfig();
        config.getRateLimit().setMaxRequests(5);
        config.getRateLimit().setWindow(Duration.ofSeconds(10));
        return new FixedWindowRateLimiter(config, clock);
    }

    private static FixedWindowRateLimiter limiter(Instant now) {
        return limiter(new MutableClock(now));
    }

    private static final class ClockStart {
        private static final Instant NOW = Instant.parse("2026-12-31T03:00:00Z");
    }
}
