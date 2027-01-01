# Rate limit

Rate limit caps new deliveries per source inside a fixed window. Duplicate retries do not consume the cap.

## Sub-features

- `limit-allow` accepts the first five new delivery ids for one source.
- `limit-deny` returns HTTP 429 and `Retry-After` for the sixth new delivery id.
- `limit-duplicate-free` lets a stored delivery retry without consuming quota.

## How to get to it (user POV)

- Post more than five new `X-Delivery-Id` values for the same `{source}` inside ten seconds.

## Driving it with control-webhook-inbox

Preconditions:

- The instance is healthy.
- Source `limitdemo` has stored no events in this database.
- Default config is 5 requests per 10 seconds.

- **Fill the window.** For `i` in 1 to 5, run `python3 .cursor/skills/verify-webhook-inbox/control-webhook-inbox ingest --source limitdemo --delivery-id lim-$i --body '{"i":'$i'}'`. Each call returns `"status": 201`.
- **Exceed the window.** Run ingest for `limitdemo` and delivery id `lim-6`. The command exits 1. Stdout JSON has `"status": 429` and a `Retry-After` header value.
- **Duplicate stays free.** Launch a fresh instance, ingest `limitdemo` / `same` once, ingest the same pair again, then ingest `limitdemo` / `other`. The retry returns 200. The new delivery returns 201.
- **Proof.** Keep the 429 JSON, including `Retry-After`.

## Gotchas

- Reusing a source that already filled the window makes the first call of a new journey return 429.
- The window is in memory. A process restart clears it. Event documents do not. `query-restart` proves the documents survive.
- Wait for the window to expire before reusing `limitdemo` on the same process.
