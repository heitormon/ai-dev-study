# Webhook inbox

This tutorial walks you through receiving one webhook, reading it back, and seeing a duplicate delivery keep the same event.

You need JDK 25 to build, because Micronaut Maven Plugin 5.0.2 requires it. The app bytecode targets Java 21. You also need Docker so MongoDB can run.

## Start the app

From `pstack/`, start MongoDB:

```bash
docker compose up -d
```

Then start the inbox:

```bash
export JAVA_HOME="$HOME/.sdkman/candidates/java/25.0.5.0+8-zulu"
./mvnw mn:run
```

Wait until the log shows that the Netty server started. The app listens on `http://127.0.0.1:8080`.

In a second terminal, check health:

```bash
curl -s http://127.0.0.1:8080/health
```

You should see JSON that contains `"status":"UP"`.

## Receive a webhook

Send one GitHub-shaped delivery:

```bash
curl -s -D - http://127.0.0.1:8080/webhooks/github \
  -H 'Content-Type: application/json' \
  -H 'X-Delivery-Id: tutorial-1' \
  -d '{"action":"opened","number":7}'
```

The status line is `HTTP/1.1 201`. The body includes an `id`, `"source":"github"`, and `"deliveryId":"tutorial-1"`. Copy the `id`.

## Read the event back

Replace `<id>` with the value you copied:

```bash
curl -s http://127.0.0.1:8080/events/<id>
```

The body matches the event from the previous step. List every event from GitHub:

```bash
curl -s 'http://127.0.0.1:8080/events?source=github'
```

The array contains the same `id`.

## Retry the same delivery

Send the same `X-Delivery-Id` again:

```bash
curl -s -D - http://127.0.0.1:8080/webhooks/github \
  -H 'Content-Type: application/json' \
  -H 'X-Delivery-Id: tutorial-1' \
  -d '{"action":"opened","number":7}'
```

The status line is `HTTP/1.1 200`. The `id` is the same as the first response. The inbox stored one event.

## Next

- To drive the running app from a script, read [Verify a change](docs/howto-verify.md). That guide also covers the daily Feature Map maintenance pass.
- For every route, header, and status code, read [HTTP reference](docs/reference.md).
- For why ingest is idempotent and rate limited, read [Inbox design](docs/explanation.md).
- For the four Part 2 workflow sequences, read [pstack workflow examples](docs/workflow.md).
- For the pstack study notes, read [pstack study](STUDY.md).
- Before you change this project, follow the study loop in [AGENTS.md](AGENTS.md).
