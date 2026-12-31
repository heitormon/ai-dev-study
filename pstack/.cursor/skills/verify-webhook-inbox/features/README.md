# Webhook inbox verification map

This directory is the maintained source for verifying the user-facing HTTP behavior of the webhook inbox. Read this index, then use the matching feature file.

## Baseline preconditions

- Build with `./mvnw -DskipTests package` on JDK 25.
- Start MongoDB with `docker compose up -d`.
- Launch with `python3 .cursor/skills/verify-webhook-inbox/control-webhook-inbox launch`.
- Run `doctor` and require `"ok": true`.
- Drive only the instance recorded in `artifacts/verify-webhook-inbox/state.json`.

## Driving conventions

- Use the CLI commands in each feature file. Do not invent curl flags unless a file says to.
- Prefer a fresh `--delivery-id` unless the journey is about duplicates.
- Capture command JSON. A status code alone is incomplete when the file asks for a later read.

## Proof and skip reporting

- Record the feature id with every artifact.
- If a precondition is missing, report the failed command and the unmet precondition.
- Do not mark a skipped path as verified through a different path.

## Features

- [Health](./health.md) covers `GET /health`.
- [Ingest](./ingest.md) covers new deliveries, duplicates, and invalid input.
- [Query](./query.md) covers list, filter, and get by id.
- [Rate limit](./rate-limit.md) covers the per-source window for new deliveries.
