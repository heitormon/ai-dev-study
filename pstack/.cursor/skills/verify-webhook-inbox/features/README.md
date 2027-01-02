# Webhook inbox verification map

This directory is the maintained source for verifying the user-facing HTTP behavior of the webhook inbox. Read this index, then use the matching feature file.

The Feature Map, [`scripts/ci-live-verify.py`](../../../../scripts/ci-live-verify.py), and the docs name the same journeys. Drive every named sub-feature. CI runs that script against the packaged jar. [`scripts/maintain-feature-map.py`](../../../../scripts/maintain-feature-map.py) compares this map, the HTTP source, and the packaged jar once a day, and fails on a mapped regression.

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
- Restart reuses the launch database: keep `runId` from `state.json`, run `cleanup`, then `launch --run-id <runId>`.

## Proof and skip reporting

- Record the feature id with every artifact.
- If a precondition is missing, report the failed command and the unmet precondition.
- Do not mark a skipped path as verified through a different path.

## Features

- [Health](./health.md) covers `health-up` and `health-down` for `GET /health`.
- [Ingest](./ingest.md) covers new deliveries, duplicates, the 409 race, and invalid input, including a missing `X-Delivery-Id` and a non-object JSON body.
- [Query](./query.md) covers newest-first list with two timestamps, filter, get by id, `query-malformed`, `query-invalid-source`, and `query-restart` after persist.
- [Rate limit](./rate-limit.md) covers the per-source window for new deliveries.
