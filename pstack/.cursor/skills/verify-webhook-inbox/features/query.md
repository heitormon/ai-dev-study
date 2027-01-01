# Query

Query lets a client list stored events, filter them by source, and fetch one event by id. Event documents survive a process restart.

## Sub-features

- `query-list` returns events newest first.
- `query-filter` returns only the requested source.
- `query-get` returns one event by UUID.
- `query-missing` returns HTTP 404 for an unknown UUID.
- `query-malformed` returns HTTP 400 for an event id that is not a UUID.
- `query-invalid-source` returns HTTP 400 for an invalid `source` query.
- `query-restart` returns the same event after a process restart.

## How to get to it (user POV)

- `GET /events`
- `GET /events?source={source}`
- `GET /events/{id}`

## Driving it with control-webhook-inbox

Preconditions:

- The instance is healthy.
- Source `orderdemo` has stored no events in this database.

- **List.** Run `python3 .cursor/skills/verify-webhook-inbox/control-webhook-inbox ingest --source orderdemo --delivery-id verify-order-old --body '{"n":1}'`. Wait until a later millisecond. Run `python3 .cursor/skills/verify-webhook-inbox/control-webhook-inbox ingest --source orderdemo --delivery-id verify-order-new --body '{"n":2}'`. Confirm the two `receivedAt` values differ and that `verify-order-new` is later. Run `python3 .cursor/skills/verify-webhook-inbox/control-webhook-inbox list`. Stdout JSON has `"status": 200`. `verify-order-new` appears before `verify-order-old`.
- **Filter.** Run `python3 .cursor/skills/verify-webhook-inbox/control-webhook-inbox list --source orderdemo`. Every item has `"source":"orderdemo"`. The first item is `verify-order-new`.
- **Get.** Run `python3 .cursor/skills/verify-webhook-inbox/control-webhook-inbox get --id <id>` for the stored event. The body `id` matches.
- **Missing.** Run `python3 .cursor/skills/verify-webhook-inbox/control-webhook-inbox get --id 00000000-0000-4000-8000-000000000000`. The command exits 1. Stdout JSON has `"status": 404`.
- **Malformed.** Run `python3 .cursor/skills/verify-webhook-inbox/control-webhook-inbox get --id not-a-uuid`. The command exits 1. Stdout JSON has `"status": 400`.
- **Invalid source.** Run `python3 .cursor/skills/verify-webhook-inbox/control-webhook-inbox list --source GitHub`. The command exits 1. Stdout JSON has `"status": 400`.
- **Restart.** Run `python3 .cursor/skills/verify-webhook-inbox/control-webhook-inbox ingest --source persistdemo --delivery-id persist-1 --body '{"k":1}'`. Record the body `id` and `runId` from `artifacts/verify-webhook-inbox/state.json`. Run `cleanup`, then `python3 .cursor/skills/verify-webhook-inbox/control-webhook-inbox launch --run-id <runId>`. Run `get --id <id>`. The body `id` and `deliveryId` match the stored event.
- **Proof.** Keep the list JSON, the get JSON, and the get JSON after restart.

## Gotchas

- An empty list on a fresh database is valid. Seed with ingest before asserting a match.
- Filter uses the source id, not a display name.
- An invalid list `source` returns 400. `GitHub` is invalid on `GET /events?source=` as well as on ingest.
- A malformed event id returns 400. An unknown UUID returns 404.
- Newest first needs two timestamps. One stored delivery does not prove order.
- `receivedAt` keeps millisecond precision. Wait until the second timestamp is later before asserting order.
- A new `launch` without `--run-id` opens a new database. Restart must reuse `runId`.
