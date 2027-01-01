# Health

Health lets a client ask whether the inbox process is ready to receive webhooks.

## Sub-features

- `health-up` returns HTTP 200 and `"status":"UP"` after launch.
- `health-down` returns HTTP 503 and `"status":"DOWN"` when MongoDB is unreachable.

## How to get to it (user POV)

- Send `GET /health` to the inbox base URL.

## Driving it with control-webhook-inbox

Preconditions:

- `launch` has written `state.json`.
- `doctor` reports `"ok": true`.

- **Read health.** Run `python3 .cursor/skills/verify-webhook-inbox/control-webhook-inbox health`. Stdout JSON has `"status": 200` and a body whose `status` is `UP`.
- **Mongo unreachable.** Stop MongoDB with `docker compose stop mongo`. Run `python3 .cursor/skills/verify-webhook-inbox/control-webhook-inbox health`. The command exits 1. Stdout JSON has `"status": 503` and a body whose `status` is `DOWN`. Start MongoDB again with `docker compose start mongo`.
- **Proof.** Keep the health JSON for `health-up` and `health-down`, and `artifacts/verify-webhook-inbox/server.log`.

## Gotchas

- A TCP connect to the port is not health. Wait for `"status":"UP"`.
- Health is not `UP` when MongoDB is unreachable.
- Mongo DOWN can take about 30 seconds. The CLI waits up to 40 seconds for that response.
- Drive the DOWN journey last. Later journeys need MongoDB.
- `InboxApiIT.healthReportsUp` does not prove the packaged jar serves `/health`.
