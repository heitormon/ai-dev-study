# Spec: Webhook inbox

**Status:** ready-for-agent

## Problem Statement

Webhook senders retry. A receiver that stores every POST creates duplicate records. Operators also need to read a stored delivery back, list recent events, and keep one noisy source from flooding the inbox.

## Solution

The inbox accepts `POST /webhooks/{source}` with `X-Delivery-Id` and a JSON object. The first accepted **Delivery** stores one **Stored Event** and returns 201. A **Retry** returns 200 and the same **Stored Event**. Clients list events newest first, filter by **Source**, and fetch one event by **Event Id**. Health reports whether MongoDB answers.

## User Stories

1. As a webhook sender, I want the first valid delivery stored, so that the inbox keeps the event.
2. As a webhook sender, I want a retry of the same delivery to return the original event, so that retries stay idempotent.
3. As a webhook sender, I want a concurrent first insert race to return 409, so that I can retry and then read the original event.
4. As a webhook sender, I want invalid source or delivery id rejected with 400, so that bad input never becomes a stored event.
5. As a client, I want to list stored events newest first, so that I can see the latest delivery.
6. As a client, I want to filter the list by source, so that I can inspect one sender.
7. As a client, I want to fetch one event by UUID, so that I can read a stored delivery.
8. As a client, I want an unknown UUID to return 404, so that missing events are explicit.
9. As an operator, I want health to report UP when MongoDB answers, so that I know the inbox can store events.
10. As an operator, I want health not UP when MongoDB is unreachable, so that a dead store is visible.
11. As a sender, I want the sixth new delivery in a ten-second window to return 429 with Retry-After, so that one source cannot flood the inbox.
12. As a sender, I want a retry of a stored delivery to skip the rate limit, so that retries are not locked out.
13. As an operator, I want stored events to survive a process restart, so that a bounce does not lose the inbox.
14. As a reviewer, I want a delivery id with a path separator rejected, so that ingest cannot be used as path traversal.

## Implementation Decisions

- The public seam is HTTP. Domain types parse **Source**, **Delivery Id**, and **Event Id** at that boundary.
- The **Inbox** module owns receive, find, and list. HTTP calls that module. Persistence and the **Rate Limit** sit behind ports.
- MongoDB stores one document per **Stored Event**. `_id` is the **Event Id**. A unique index on `{ source, deliveryId }` is the **Delivery** identity.
- Concurrent insert conflict maps to HTTP 409. The client retries and then sees 200.
- Default **Rate Limit** is 5 new deliveries per **Source** per 10 seconds.
- Micronaut on Java, packaged as a jar. Local MongoDB runs in Docker.

## Testing Decisions

- Tests verify behavior through public seams: HTTP for the inbox contract, domain types for parse rules, and the store against MongoDB.
- A good test names a user-visible outcome and uses independent expected values.
- HTTP tests cover create, retry, conflict, invalid input, list order, filter, get, missing, rate limit, and health.
- Live proof drives the packaged jar, including restart and health DOWN.

## Out of Scope

- Authentication of webhook senders
- Fan-out to downstream consumers
- A UI

## Further Notes

The HTTP contract matches the study inbox so the three strategies can be compared on the same use case.
