# Ingest

Ingest lets a sender post one webhook delivery and later read the stored event. A retry with the same delivery id returns the original event.

## Sub-features

- `ingest-create` stores a new delivery and returns HTTP 201.
- `ingest-duplicate` returns HTTP 200 and the original id.
- `ingest-conflict` returns HTTP 409 when two inserts race on the same delivery. A later retry returns HTTP 200 and the original id.
- `ingest-invalid-source` returns HTTP 400 for a source that fails the id rule.
- `ingest-invalid-delivery` returns HTTP 400 for a delivery id with a slash or an ISO control character.
- `ingest-missing-delivery` returns HTTP 400 when `X-Delivery-Id` is absent.
- `ingest-invalid-body` returns HTTP 400 for a JSON body that is not an object.
- `ingest-dry-run` prints the request and stores nothing.

## How to get to it (user POV)

- `POST /webhooks/{source}` with header `X-Delivery-Id` and a JSON object body.

## Driving it with control-webhook-inbox

Preconditions:

- The instance is healthy.
- Delivery id `verify-ingest-1` is unused for source `github`.
- Each race attempt uses a fresh source so the window stays empty.

- **Create.** Run `python3 .cursor/skills/verify-webhook-inbox/control-webhook-inbox ingest --source github --delivery-id verify-ingest-1 --body '{"action":"opened"}'`. Stdout JSON has `"status": 201` and a body `id`.
- **Read back.** Run `python3 .cursor/skills/verify-webhook-inbox/control-webhook-inbox get --id <id>` with the id from create. The body `deliveryId` is `verify-ingest-1`.
- **Duplicate.** Run the same ingest command again. Stdout JSON has `"status": 200` and the same `id`.
- **Race.** Run `python3 .cursor/skills/verify-webhook-inbox/control-webhook-inbox ingest-race --source race<n> --delivery-id race-<n> --body '{"action":"race"}'` with a fresh source and delivery id. Repeat until one response has `"status": 409`. Then ingest that same source and delivery id. The retry has `"status": 200` and the original `id`. List that source and confirm one event.
- **Invalid source.** Run `python3 .cursor/skills/verify-webhook-inbox/control-webhook-inbox ingest --source GitHub --delivery-id verify-bad --body '{"action":"opened"}'`. The command exits 1. Stdout JSON has `"status": 400`.
- **Invalid delivery.** Run `python3 .cursor/skills/verify-webhook-inbox/control-webhook-inbox ingest --source github --delivery-id '../escape-probe' --body '{"action":"opened"}'`. The command exits 1. Stdout JSON has `"status": 400`. Then run ingest with `--delivery-id` set to a value that contains an ISO control character, such as `abc` plus U+0001 plus `def`. That call also exits 1 with `"status": 400`.
- **Missing delivery id.** Run `python3 .cursor/skills/verify-webhook-inbox/control-webhook-inbox ingest --source github --omit-delivery-id --body '{"action":"opened"}'`. The command exits 1. Stdout JSON has `"status": 400`.
- **Invalid body.** Run `python3 .cursor/skills/verify-webhook-inbox/control-webhook-inbox ingest --source github --delivery-id array-body --body '[]' --raw-body`. The command exits 1. Stdout JSON has `"status": 400`.
- **Dry run.** Run `python3 .cursor/skills/verify-webhook-inbox/control-webhook-inbox ingest --source github --delivery-id verify-dry --body '{"action":"opened"}' --dry-run`. Then list events. No event has `deliveryId` `verify-dry`.
- **Proof.** Keep `artifacts/verify-webhook-inbox/last-ingest.json`, `artifacts/verify-webhook-inbox/last-ingest-race.json`, and the get JSON for the created id.

## Gotchas

- Source ids are lowercase. `GitHub` is invalid.
- A delivery id with a slash is invalid.
- A delivery id with an ISO control character is invalid.
- A missing `X-Delivery-Id` is invalid. Drive that path with `--omit-delivery-id`.
- A JSON array body is invalid. Drive that path with `--raw-body`. The default ingest command still requires a JSON object.
- A 201 without a later get does not prove the event is readable.
- Dry run must not change `last-ingest.json` from a previous real ingest. Check list, not that file.
- A sequential retry returns 200. HTTP 409 appears only when two inserts race past the first `findByDelivery`.
- A race can return 201 and 200 when the second request finds the stored delivery. Retry with a new source and delivery id until 409 appears. A fresh source keeps the race off the `github` window and off a filled window.
