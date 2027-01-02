# Verify a change

Use this guide when you change ingest, query, rate limit, or health. Drive the real HTTP API. Do not treat a green compile as proof.

## Follow the change sequence

Do this before you treat the change as done.

1. For a bug, reproduce it on the current packaged jar with [`verify-webhook-inbox`](../.cursor/skills/verify-webhook-inbox/SKILL.md). Keep the JSON.
2. Write the failing unit or HTTP test first when that path is cheap. Run the new test. Confirm it fails for the intended reason.
3. Implement the change.
4. Run the automated suite below.
5. Drive every Feature Map journey on the packaged jar. Keep live proof even when the unit test is green.
6. Put the before-and-after JSON in the pull request.

When a cheap unit or HTTP test does not exist, use the closest executable check and say why. Keep live proof on the packaged jar either way.

## Run the automated suite

Docker must be running. Testcontainers starts MongoDB for the store tests and for `InboxApiIT`.

```bash
export JAVA_HOME="$HOME/.sdkman/candidates/java/25.0.5.0+8-zulu"
./mvnw test
./mvnw verify
```

`./mvnw test` runs unit and architecture tests. It must report `Tests run: 41, Failures: 0`. `./mvnw verify` also runs `InboxApiIT` and must report `Tests run: 14, Failures: 0` for that class. Domain tests call the types. Application tests mock the outbound ports. Infrastructure tests cover the adapters. `MongoEventStoreTest` talks to MongoDB. `InboxApiIT` covers the HTTP contract, including a malformed event id, a missing `X-Delivery-Id`, a non-object JSON body, and an invalid `source` on `GET /events?source=`. `DeliveryIdTest` rejects an ISO control character. ArchUnit closes the `config` package and rejects `Optional` as a method parameter.

## Drive the live app

Start MongoDB, build once, then use the verification CLI:

```bash
docker compose up -d
export JAVA_HOME="$HOME/.sdkman/candidates/java/25.0.5.0+8-zulu"
./mvnw -DskipTests package
python3 .cursor/skills/verify-webhook-inbox/control-webhook-inbox launch
python3 .cursor/skills/verify-webhook-inbox/control-webhook-inbox doctor
python3 .cursor/skills/verify-webhook-inbox/control-webhook-inbox ingest \
  --source github --delivery-id verify-1 --body '{"action":"opened"}'
python3 .cursor/skills/verify-webhook-inbox/control-webhook-inbox list --source github
python3 .cursor/skills/verify-webhook-inbox/control-webhook-inbox cleanup
```

`launch` writes process state under `artifacts/verify-webhook-inbox/`. Each launch uses its own MongoDB database. `cleanup` stops the process this run started. It keeps `state.json` and the other proof files in that directory.

Drive every journey named in the [Feature Map](../.cursor/skills/verify-webhook-inbox/features/README.md). List proof is `query-list` and the other query journeys. Leave `GET /events` timing out of verification. CI runs the same map with:

```bash
python3 scripts/ci-live-verify.py
```

That script covers `health-up`, `health-down`, ingest including `ingest-conflict`, `ingest-missing-delivery`, and `ingest-invalid-body`, `query-list` with two timestamps, `query-malformed`, `query-invalid-source`, `query-restart`, and the rate-limit journeys.

A maintain pass drives every named journey on the packaged jar. If a mapped behavior fails, report the regression. Do not weaken the Feature Map, drop a probe, or lower an oracle floor to make the pass succeed.

GitHub Actions runs that pass once a day from [`.github/workflows/pstack-maintain.yml`](../../.github/workflows/pstack-maintain.yml), so the map does not depend on someone remembering. The scheduled job compares the Feature Map, the HTTP source, and the packaged jar:

```bash
python3 scripts/maintain-feature-map.py
```

The command fails on a mapped regression. `python3 scripts/maintain-feature-map.py --compare-only` checks the map against the HTTP source and `scripts/ci-live-verify.py` without driving the jar.

## Check the ingest race and retry property

After a change to ingest or `MongoEventStore`, run:

```bash
python3 scripts/check-ingest-race.py
```

The property is: two deliveries with the same source and `X-Delivery-Id` never store two events, and a later retry returns the original event. The command model-checks that property, and it requires the same check to fail on the variant that drops the unique `{ source, deliveryId }` index. Keep `InboxApiIT.concurrentDuplicateInsertReturnsConflictThenRetryReturnsTheOriginal`. Read [`.cursor/skills/check-ingest-race/SKILL.md`](../.cursor/skills/check-ingest-race/SKILL.md) for the bound, the covered code, and how to read a counterexample.

## Check that the oracle is intact

```bash
python3 scripts/lock-oracle.py
```

The lock fails when the checks in this guide get weaker. Its registry, at the top of `scripts/lock-oracle.py`, holds the test count floors, the required test classes, the path-traversal probe, the Feature Map journeys, the live-script tokens, the documented journey names, and the required evidence files. The suite may grow past the floors.

- `static` reads the files. CI runs it before the tests. It also fails when `AGENTS.md`, `STUDY.md`, this guide, or `docs/workflow.md` drop the change-sequence tokens.
- `counts` reads the reports from `./mvnw verify`. Skipped tests do not count.
- `evidence` checks the proof files after the live run.
- `prove` weakens a copy of the project in each way the registry covers, and requires `static` to reject every one. Run it after you change the lock.

With no mode, the script runs `static`, and adds `counts` and `evidence` when their files exist.

## Check rate limit

On a fresh database, send six new delivery ids for one source. The sixth response must be HTTP 429 with `Retry-After`.

## If doctor fails

Read `artifacts/verify-webhook-inbox/server.log`. Confirm MongoDB is reachable and that nothing else owns the port in `artifacts/verify-webhook-inbox/state.json`. Run `cleanup`, then `launch` again.
