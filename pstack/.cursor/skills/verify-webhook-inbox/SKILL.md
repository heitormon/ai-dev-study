---
name: verify-webhook-inbox
description: Drive the Micronaut webhook inbox over HTTP, capture JSON evidence, and prove ingest, query, rate limit, health, restart, and the 409 race. Use when verifying this repo, reproducing an inbox bug, or checking a change against the live API.
---

# Verify webhook inbox

This skill drives the real Micronaut process. A passing `./mvnw test` is not a substitute for these commands.

The CLI is `.cursor/skills/verify-webhook-inbox/control-webhook-inbox`. Run it with `python3`. Every command prints JSON.

Read [features/README.md](features/README.md) before driving a feature.

## Launch

Build once per checkout change:

```bash
export JAVA_HOME="$HOME/.sdkman/candidates/java/25.0.5.0+8-zulu"
./mvnw -DskipTests package
```

Start an isolated instance:

```bash
python3 .cursor/skills/verify-webhook-inbox/control-webhook-inbox launch
```

Ready means `GET /health` returns `"status":"UP"`. Launch writes `artifacts/verify-webhook-inbox/state.json` with pid, port, base URL, and database name. Each launch uses its own MongoDB database, named `inbox_verify_<runId>`, through `MONGODB_URI`. MongoDB must already be reachable. Start it with `docker compose up -d`.

Do not drive an instance this run did not start. Two launches need two databases. The CLI refuses a second launch while the recorded pid is alive.

## Doctor

```bash
python3 .cursor/skills/verify-webhook-inbox/control-webhook-inbox doctor
```

Doctor is read-only. It checks that the recorded pid is alive and that `/health` is `UP`. If doctor fails, read `artifacts/verify-webhook-inbox/server.log`, run cleanup, then launch again.

## Drive

```bash
python3 .cursor/skills/verify-webhook-inbox/control-webhook-inbox health
python3 .cursor/skills/verify-webhook-inbox/control-webhook-inbox ingest --source github --delivery-id d1 --body '{"action":"opened"}'
python3 .cursor/skills/verify-webhook-inbox/control-webhook-inbox ingest --source github --delivery-id d1 --body '{"action":"opened"}' --dry-run
python3 .cursor/skills/verify-webhook-inbox/control-webhook-inbox ingest --source github --omit-delivery-id --body '{"action":"opened"}'
python3 .cursor/skills/verify-webhook-inbox/control-webhook-inbox ingest --source github --delivery-id array-body --body '[]' --raw-body
python3 .cursor/skills/verify-webhook-inbox/control-webhook-inbox ingest-race --source race0 --delivery-id race-0 --body '{"action":"race"}'
python3 .cursor/skills/verify-webhook-inbox/control-webhook-inbox list --source github
python3 .cursor/skills/verify-webhook-inbox/control-webhook-inbox get --id <uuid>
```

`--dry-run` on ingest prints the request and sends nothing. Confirm that by listing events after a dry run.

`--omit-delivery-id` posts with no `X-Delivery-Id`. `--raw-body` sends `--body` as-is, so a JSON array can reach the server.

`ingest-race` posts the same delivery twice at once. Repeat until one response is HTTP 409, then retry ingest and read the original id.

Restart keeps the MongoDB database: read `runId` from `state.json`, run `cleanup`, then `launch --run-id <runId>`.

Health DOWN needs MongoDB stopped. `health` waits up to 40 seconds, because the MongoDB driver can take about 30 seconds to report the outage.

Use the feature files for the full journeys. Drive every named sub-feature. `python3 scripts/ci-live-verify.py` executes that same map. `python3 scripts/maintain-feature-map.py` compares the Feature Map, the HTTP source, and the packaged jar, and fails on a mapped regression.

## Evidence

Proof lives in `artifacts/verify-webhook-inbox/`. Keep at least:

- `state.json` from launch
- command JSON on stdout
- `last-ingest.json` after ingest
- `last-ingest-race.json` after `ingest-race`
- `server.log`

Exercise the public HTTP routes. Do not write event documents by hand. Capture the ingest response and the later `get` or `list` that shows the stored event.

## Cleanup

```bash
python3 .cursor/skills/verify-webhook-inbox/control-webhook-inbox cleanup
```

Cleanup kills only the pid in `state.json`. It keeps `state.json`, marked `"stopped": true`, with the other proof files in `artifacts/verify-webhook-inbox/`. The next launch overwrites it. The MongoDB database from that launch stays on the server.

## Helpers

`control-webhook-inbox` is the only helper. `python3 .cursor/skills/verify-webhook-inbox/control-webhook-inbox --help` lists subcommands.
