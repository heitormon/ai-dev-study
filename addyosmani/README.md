# Webhook inbox

This tutorial receives one webhook, reads it back, and retries the same delivery.

You need JDK 25 and Docker.

## Start the app

From `addyosmani/`:

```bash
docker compose up -d
export JAVA_HOME="$HOME/.sdkman/candidates/java/25.0.5.0+8-zulu"
./mvnw mn:run
```

The app listens on `http://127.0.0.1:8080`.

## Receive a delivery

```bash
curl -s -D - http://127.0.0.1:8080/webhooks/github \
  -H 'Content-Type: application/json' \
  -H 'X-Delivery-Id: tutorial-1' \
  -d '{"action":"opened","number":7}'
```

The status line is `HTTP/1.1 201`. Copy the `id`. Then `GET /events/<id>`. Retry the same `X-Delivery-Id` and expect `HTTP/1.1 200` with the same `id`.

## Prove a change

```bash
./mvnw verify
python3 scripts/quality-gate.py
./mvnw -DskipTests package
python3 scripts/prove-inbox.py
```

Read [STUDY.md](STUDY.md) for the agent-skills lifecycle used on this build. The contract is [SPEC.md](SPEC.md).
