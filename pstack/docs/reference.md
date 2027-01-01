# HTTP reference

Base URL for local runs: `http://127.0.0.1:8080`.

## Environment

| Name | Default | Meaning |
|---|---|---|
| `MICRONAUT_SERVER_PORT` | `8080` | Listen port |
| `MONGODB_URI` | `mongodb://127.0.0.1:27017/inbox` | MongoDB connection string. The path is the database name |
| `webhook.rate-limit.max-requests` | `5` | New deliveries allowed per source per window |
| `webhook.rate-limit.window` | `10s` | Fixed window length |

## `GET /health`

Returns Micronaut health JSON. A live process reports `UP` when MongoDB answers a ping. If MongoDB is unreachable, health is not `UP`.

## `POST /webhooks/{source}`

Accepts one webhook delivery.

Path `source` must match `[a-z0-9][a-z0-9_-]{0,63}`.

Headers:

| Header | Required | Meaning |
|---|---|---|
| `Content-Type` | yes | `application/json` |
| `X-Delivery-Id` | yes | Idempotency key. After trim, 1 to 128 characters. Must be a single path segment, with no `/`, `\`, or ISO control characters |

Body: a JSON object.

| Status | When |
|---|---|
| `201` | New delivery stored |
| `200` | Same `source` and `X-Delivery-Id` already stored |
| `400` | Invalid source, delivery id, or body |
| `409` | Concurrent insert hit the unique delivery index |
| `429` | Source exceeded the window for new deliveries |

A `201` or `200` body is a stored event:

```json
{
  "id": "2c0a0f3e-6d1a-4c0b-9f2e-1a2b3c4d5e6f",
  "source": "github",
  "deliveryId": "tutorial-1",
  "payload": {"action": "opened"},
  "receivedAt": "2026-12-31T01:00:00Z"
}
```

A `429` response includes `Retry-After` in seconds.

## `GET /events`

Returns stored events, newest first. Optional query `source` filters by source id. An invalid `source` returns `400`.

## `GET /events/{id}`

Returns one stored event. `id` must be a UUID. An id that is not a UUID returns `400`. Unknown ids return `404`.

## Error body

```json
{"code":"invalid_request","message":"..."}
```

`code` is `invalid_request`, `not_found`, `conflict`, or `rate_limited`.
