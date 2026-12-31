package study.webhook.port;

import study.webhook.domain.SourceId;

import java.time.Duration;

public interface RateLimiter {

    Decision check(SourceId source);

    record Decision(boolean allowed, Duration retryAfter) {
        public static Decision allow() {
            return new Decision(true, Duration.ZERO);
        }

        public static Decision deny(Duration retryAfter) {
            return new Decision(false, retryAfter);
        }
    }
}
