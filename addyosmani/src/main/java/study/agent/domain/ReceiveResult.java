package study.agent.domain;

import java.time.Duration;

public sealed interface ReceiveResult {

    record Accepted(StoredEvent event) implements ReceiveResult {
    }

    record Retry(StoredEvent event) implements ReceiveResult {
    }

    record RateLimited(SourceId source, Duration retryAfter) implements ReceiveResult {
    }
}
