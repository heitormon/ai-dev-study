# Health

Health lets a client ask whether the inbox process is ready to receive webhooks.

## Sub-features

- `health-up` returns HTTP 200 and `"status":"UP"` after launch.

## How to get to it (user POV)

- Send `GET /health` to the inbox base URL.

## Driving it with control-webhook-inbox

Preconditions:

- `launch` has written `state.json`.
- `doctor` reports `"ok": true`.

- **Read health.** Run `python3 .cursor/skills/verify-webhook-inbox/control-webhook-inbox health`. Stdout JSON has `"status": 200` and a body whose `status` is `UP`.
- **Proof.** Keep the health JSON and `artifacts/verify-webhook-inbox/server.log`.

## Gotchas

- A TCP connect to the port is not health. Wait for `"status":"UP"`.
- Health is not `UP` when MongoDB is unreachable.
- `InboxApiIT.healthReportsUp` does not prove the packaged jar serves `/health`.
