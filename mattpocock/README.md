# Webhook inbox

This tutorial receives one webhook, reads it back, and retries the same delivery.

You need JDK 25 and Docker.

## Start the app

From `mattpocock/`:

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

The status line is `HTTP/1.1 201`. Copy the `id`.

## Read the stored event

```bash
curl -s http://127.0.0.1:8080/events/<id>
```

## Retry the same delivery

Send the same `X-Delivery-Id` again. The status line is `HTTP/1.1 200` and the `id` is unchanged.

## Prove a change

```bash
./mvnw verify
./mvnw -DskipTests package
python3 scripts/prove-inbox.py
```

Read [STUDY.md](STUDY.md) for the Matt Pocock skills loop used on this build.
