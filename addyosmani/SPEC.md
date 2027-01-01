# Spec: Webhook inbox — V1

## Objective

Build a webhook inbox that stores one event per delivery and returns that event on retry. Senders POST to `/webhooks/{source}`. Clients read events over HTTP. Success means the packaged jar survives the live journeys in this spec.

## Tech Stack

- Java 21 bytecode, JDK 25 to build
- Micronaut 5.2.10
- MongoDB 7
- JUnit 5, Testcontainers

## Commands

```
Build: ./mvnw -DskipTests package
Test: ./mvnw test
Verify: ./mvnw verify
Live proof: python3 scripts/prove-inbox.py
Constraints: python3 scripts/quality-gate.py
Dev: ./mvnw mn:run
```

## Project Structure

```
SPEC.md                 → this contract
CONSTRAINTS.md          → quality bar
tasks/                  → plan and todo
src/main/java/study/agent
  domain/               → source, delivery id, stored event
  application/          → ingest, find, list
  http/                 → HTTP adapters
  infrastructure/       → MongoDB and rate limiter
src/test/java/study/agent
scripts/prove-inbox.py  → packaged jar journeys
```

## Code Style

Validate at the HTTP boundary. Use cases take domain types. Example:

```java
ReceiveResult result = ingestWebhook.execute(sourceId, deliveryKey, payload);
```

## Testing Strategy

- Small: domain parse rules and ingest use case with a fake store
- Medium: `InboxApiIT` against embedded HTTP and Testcontainers MongoDB
- Large: `scripts/prove-inbox.py` against the packaged jar

HTTP tests cover create, retry, conflict, invalid input, newest-first list, filter, get, missing, rate limit, and health.

## Boundaries

- Always: run `./mvnw verify` and the live proof before calling the change done; keep `../escape-probe` rejected
- Ask first: change the HTTP contract, rate-limit defaults, or MongoDB identity index
- Never: commit secrets; delete a failing test to get green; weaken `CONSTRAINTS.md` to pass

## Success Criteria

- First valid delivery returns 201 and is readable by event id
- Retry of the same source and delivery id returns 200 and the original id
- Concurrent first inserts can return 409; a later retry returns 200
- Invalid source or `../escape-probe` returns 400
- List is newest first and can filter by source
- Unknown UUID returns 404
- Sixth new delivery in the window returns 429 with Retry-After
- Retry does not consume rate-limit quota
- Restart still returns a stored event
- Health is UP with MongoDB and not UP when MongoDB is unreachable

## Out of Scope (Deferred)

- Sender authentication
- Downstream fan-out
- UI

## Open Questions

None. The study brief locked the use case.
