# Inbox design

Webhook senders retry. A retry must not create a second event. The inbox treats `(source, X-Delivery-Id)` as the identity of a delivery. The first successful store returns `201`. Later posts with the same pair return `200` and the original event.

Rate limit applies only to new deliveries. A retry of a stored delivery does not consume quota. That choice keeps a sender from being locked out by its own retries. The limiter uses a fixed window per source. The window lives in process memory, so a restart clears it. Event files survive a restart.

The store writes one JSON file per delivery and one JSON file per event id. Writes go to a temporary file, then rename into place. On startup the process rebuilds both indexes from the delivery files. A crash between the two writes can leave a delivery file without an id file. Rebuild recreates the missing id file.

Validation sits on the HTTP boundary. Controllers parse `source`, `X-Delivery-Id`, and the JSON object into domain types. Use cases in `application` trust those types. Methods take a concrete value or a second overload. `Optional` stays a return type.

Domain types stay free of Micronaut. `StoredEvent` is a plain record. JSON for HTTP lives in `EventResponse`. JSON on disk lives in `EventDocument`. Config lives in `WebhookConfig` under `config`. Outbound ports live in `port`. Their implementations live in `infrastructure`: `FileEventStore` and `FixedWindowRateLimiter`. `IngestWebhook`, `FindEvent`, and `ListEvents` depend on those ports. `ApplicationFactory` wires use cases into Micronaut so application classes stay free of framework annotations. `./mvnw test` runs unit tests and ArchUnit rules by package role: `domain`, `port`, `application`, `http`, `config`, and `infrastructure`. Domain tests call the types directly. Application tests mock `EventStore` and `RateLimiter` and assert the outbound calls. Infrastructure tests exercise `FileEventStore` and `FixedWindowRateLimiter`. `./mvnw verify` also runs `InboxApiIT` against the embedded HTTP server. A new outbound adapter belongs in `infrastructure`. HTTP and other packages cannot call ports.

Two processes can run at once when each has its own `WEBHOOK_DATA_DIR` and port. Two processes that share one data directory would race on the same files. The verification CLI always gives each launch its own directory.
