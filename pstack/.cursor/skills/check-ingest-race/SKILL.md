---
name: check-ingest-race
description: Model-check that two webhook deliveries with the same source and X-Delivery-Id never store two events, and that a later retry returns the original event. Use when IngestWebhook, MongoEventStore, or the ingest HTTP mapping changes.
---

# Check the ingest race and retry property

A test checks the interleavings someone wrote down. This skill checks every order of the ingest steps in a stated bound.

## Property

Two deliveries with the same source and `X-Delivery-Id` never store two events, and a later retry returns the original event.

Harm: a sender retry, or two overlapping posts of one delivery, would leave two stored events. A later read or retry could then return either event, and the inbox would no longer treat `(source, X-Delivery-Id)` as one delivery.

## When to run

Run the check after a change to any of these:

- `src/main/java/study/webhook/application/IngestWebhook.java` (`execute`)
- `src/main/java/study/webhook/infrastructure/MongoEventStore.java` (`findByDelivery`, `saveNew`, `ensureIndexes`)
- `src/main/java/study/webhook/http/WebhookController.java` (`ingest`)
- `src/main/java/study/webhook/http/DuplicateDeliveryExceptionHandler.java`
- `formal/ingest-race/`

Keep `InboxApiIT.concurrentDuplicateInsertReturnsConflictThenRetryReturnsTheOriginal`. That HTTP test still drives one real race. This check covers the orders that test can miss.

## Command

From `pstack/`:

```bash
python3 scripts/check-ingest-race.py
```

The command needs Java 11 or later. It downloads TLA+ tools `v1.8.0` (`tla2tools.jar`, SHA-256 `31fe0a81bb10c68f42b1a3fbfb9b3134122e866bfe6191869291b4d41a55191c`) into `.cache/tla/` on the first run.

Pass means all of these hold:

- `MongoEventStore.ensureIndexes` still creates the unique `{ source, deliveryId }` index
- `IngestWebhook.execute` still calls `findByDelivery`, then `RateLimiter.check`, then `saveNew`
- TLC finds no violation of `AtMostOneEvent` or `RetryReturnsOriginal` on `formal/ingest-race/IngestRace.cfg` (`UniqueIndex = TRUE`)
- TLC still violates the property on `formal/ingest-race/DropUniqueIndex.cfg` (`UniqueIndex = FALSE`)

The last line is the proof that the check can still fail. A pass on the current model alone is not enough.

## How to read a result

Read every TLC result with the pstack `/statechart` skill. It turns an invariant violation into the shortest path in plain words. When the check passes, `/statechart` draws how the two deliveries and the retry move.

Tell a counterexample as steps in the code:

1. The first delivery misses `findByDelivery`.
2. The second delivery also misses `findByDelivery`.
3. Both pass `RateLimiter.check`.
4. Both `saveNew` inserts succeed.
5. The store now holds two events for one `(source, X-Delivery-Id)`.
6. A later retry calls `findByDelivery`, and `find().first()` returns one of those two events.

That path is what `DropUniqueIndex.cfg` shows. On the current unique index, step 4 rejects the second insert, HTTP returns 409, and the retry returns the original event with 200.

A TLC parse error, a missing Java runtime, or a checksum mismatch is a tooling failure. Fix the tool, then rerun. Do not weaken `AtMostOneEvent` or `RetryReturnsOriginal` to make the current model pass.

If the current code breaks the property, report the counterexample. Do not edit the property or the model until it passes.

## Bounds and what is left out

The model checks one source, one delivery id, two concurrent first deliveries, and one later retry. Each of `findByDelivery`, `RateLimiter.check`, and `saveNew` is one indivisible step, matching those calls. `RateLimiter.check` always allows, because two new deliveries sit under the default window of 5. Both racers can still spend quota.

Left out: more than two concurrent first deliveries, two processes with separate in-memory limiters, a rate-limit deny, payload differences, MongoDB replica lag, and a crash between insert and the HTTP response. `InboxApiIT` and the live verification skill still cover HTTP status codes on the running process. A pass here covers this model and bound, not the whole inbox.

## Coverage record

| Model step | Code |
|---|---|
| `FindByDelivery` | `IngestWebhook.execute` → `EventStore.findByDelivery` → `MongoEventStore.findByDelivery` |
| `CheckQuota` | `IngestWebhook.execute` → `RateLimiter.check` |
| `SaveNew` with `UniqueIndex = TRUE` | `MongoEventStore.saveNew` and the unique index in `ensureIndexes`; `DuplicateDeliveryExceptionHandler` maps the conflict to 409 |
| `SaveNew` with `UniqueIndex = FALSE` | the same insert with that unique index removed |
| Retry `FindByDelivery` hit | `IngestWebhook.execute` returns `IngestOutcome.Duplicate`; `WebhookController` maps that to 200 and the original event |

Sync commit: `06986dcf812276bc1d3e78814d24b38e6b0eca4c`. That is the `main` commit whose `IngestWebhook` and `MongoEventStore` this model describes. After you confirm the model still matches the code at a later commit, move this sync commit forward to that commit. Do not move it only because TLC passed.

If a covered function gains a step, loses the unique index, or maps 409 differently, update `formal/ingest-race/IngestRace.tla` from the code first, then rerun. After `/maintain-formal-verification-skill` if a merge changed the covered code and this skill was not run.
