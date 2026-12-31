package study.webhook.domain;

import java.time.Duration;

public sealed interface IngestOutcome {

    record Accepted(StoredEvent event) implements IngestOutcome {
    }

    record Duplicate(StoredEvent event) implements IngestOutcome {
    }

    record RateLimited(SourceId source, Duration retryAfter) implements IngestOutcome {
    }
}
