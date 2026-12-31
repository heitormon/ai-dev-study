# Verify a change

Use this guide after you change ingest, query, rate limit, or health. Drive the real HTTP API. Do not treat a green compile as proof.

## Run the automated suite

Docker must be running. Testcontainers starts MongoDB for the store tests and for `InboxApiIT`.

```bash
export JAVA_HOME="$HOME/.sdkman/candidates/java/25.0.5.0+8-zulu"
./mvnw test
./mvnw verify
```

`./mvnw test` runs unit and architecture tests. It must report `Tests run: 39, Failures: 0`. `./mvnw verify` also runs `InboxApiIT` and must report `Tests run: 10, Failures: 0` for that class. Domain tests call the types. Application tests mock the outbound ports. Infrastructure tests cover the adapters. `MongoEventStoreTest` talks to MongoDB. `InboxApiIT` covers the HTTP contract. ArchUnit rejects `Optional` as a method parameter.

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

`launch` writes process state under `artifacts/verify-webhook-inbox/`. Each launch uses its own MongoDB database. `cleanup` stops the process this run started. Proof files stay in that directory.

## Check rate limit

On a fresh database, send six new delivery ids for one source. The sixth response must be HTTP 429 with `Retry-After`.

## If doctor fails

Read `artifacts/verify-webhook-inbox/server.log`. Confirm MongoDB is reachable and that nothing else owns the port in `artifacts/verify-webhook-inbox/state.json`. Run `cleanup`, then `launch` again.
