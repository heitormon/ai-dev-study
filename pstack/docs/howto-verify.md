# Verify a change

Use this guide after you change ingest, query, rate limit, or health. Drive the real HTTP API. Do not treat a green compile as proof.

## Run the automated suite

```bash
export JAVA_HOME="$HOME/.sdkman/candidates/java/25.0.5.0+8-zulu"
./mvnw test
./mvnw verify
```

`./mvnw test` runs unit and architecture tests. It must report `Tests run: 38, Failures: 0`. `./mvnw verify` also runs `InboxApiIT` and must report `Tests run: 9, Failures: 0` for that class. Domain tests call the types. Application tests mock the outbound ports. Infrastructure tests cover the adapters. `InboxApiIT` covers the HTTP contract. ArchUnit rejects `Optional` as a method parameter.

## Drive the live app

Build once, then use the verification CLI:

```bash
export JAVA_HOME="$HOME/.sdkman/candidates/java/25.0.5.0+8-zulu"
./mvnw -DskipTests package
python3 .cursor/skills/verify-webhook-inbox/control-webhook-inbox launch
python3 .cursor/skills/verify-webhook-inbox/control-webhook-inbox doctor
python3 .cursor/skills/verify-webhook-inbox/control-webhook-inbox ingest \
  --source github --delivery-id verify-1 --body '{"action":"opened"}'
python3 .cursor/skills/verify-webhook-inbox/control-webhook-inbox list --source github
python3 .cursor/skills/verify-webhook-inbox/control-webhook-inbox cleanup
```

`launch` writes process state under `artifacts/verify-webhook-inbox/`. `cleanup` stops the process this run started. Proof files stay in that directory.

## Check rate limit

On a fresh data directory, send six new delivery ids for one source. The sixth response must be HTTP 429 with `Retry-After`.

## If doctor fails

Read `artifacts/verify-webhook-inbox/server.log`. Confirm nothing else owns the port in `artifacts/verify-webhook-inbox/state.json`. Run `cleanup`, then `launch` again.
