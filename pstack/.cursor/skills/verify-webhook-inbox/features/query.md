# Query

Query lets a client list stored events, filter them by source, and fetch one event by id.

## Sub-features

- `query-list` returns events newest first.
- `query-filter` returns only the requested source.
- `query-get` returns one event by UUID.
- `query-missing` returns HTTP 404 for an unknown UUID.

## How to get to it (user POV)

- `GET /events`
- `GET /events?source={source}`
- `GET /events/{id}`

## Driving it with control-webhook-inbox

Preconditions:

- The instance is healthy.
- Ingest has stored at least one event for source `github` with delivery id `verify-query-1`.

- **List.** Run `python3 .cursor/skills/verify-webhook-inbox/control-webhook-inbox list`. Stdout JSON has `"status": 200` and an array that includes `verify-query-1`.
- **Filter.** Run `python3 .cursor/skills/verify-webhook-inbox/control-webhook-inbox list --source github`. Every item has `"source":"github"`.
- **Get.** Run `python3 .cursor/skills/verify-webhook-inbox/control-webhook-inbox get --id <id>` for the stored event. The body `id` matches.
- **Missing.** Run `python3 .cursor/skills/verify-webhook-inbox/control-webhook-inbox get --id 00000000-0000-4000-8000-000000000000`. The command exits 1. Stdout JSON has `"status": 404`.
- **Proof.** Keep the list JSON and the get JSON.

## Gotchas

- An empty list on a fresh data directory is valid. Seed with ingest before asserting a match.
- Filter uses the source id, not a display name.
