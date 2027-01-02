# pstack study

This project is the pstack case in the [AI development study](../README.md). The artifact is a Micronaut webhook inbox. The study asks whether an agent can close the coding loop on a real Java service. The agent understands the current code, designs the change, implements it, and proves the result on the running process. The project then keeps checks that fail when a later change drifts.

[`README.md`](README.md) is the inbox tutorial. This page maps the pstack sources, the loop, and the lessons. Agents that open this project follow the loop in [`AGENTS.md`](AGENTS.md).

## Sources used for the study

The study opened with this brief. Add the pstack skills. Start from [`poteto-mode`](https://github.com/cursor/plugins/blob/main/pstack/skills/poteto-mode/SKILL.md). Read the two articles. Summarize them. Then build a real Java Micronaut example that exercises the points in those articles.

Repo:

- Plugin: [cursor/plugins pstack](https://github.com/cursor/plugins/tree/main/pstack)
- Entry skill: [`pstack/skills/poteto-mode/SKILL.md`](https://github.com/cursor/plugins/blob/main/pstack/skills/poteto-mode/SKILL.md)
- Plugin docs: [pstack README](https://github.com/cursor/plugins/blob/main/pstack/README.md) and the [pstack guide](https://github.com/cursor/plugins/blob/main/pstack/docs/guide/README.md)

Articles:

- [The Complete Guide to pstack Part 1](https://x.com/poteto/status/2094457600259842065) covers the verification skill, an agent-friendly CLI, and the Feature Map.
- [The Complete Guide to pstack Part 2](https://x.com/poteto/status/2097732320606507506) covers context, `/teach`, `/how`, `/why`, and design in code.

Readable copies of the articles:

- [Part 1 on poteto.fyi](https://poteto.fyi/en/articles/the-complete-guide-to-pstack-pt-1/)
- [Part 2 on poteto.fyi](https://poteto.fyi/en/articles/the-complete-guide-to-pstack-pt-2/)

The study read the plugin from the installed Cursor copy, version `0.15.51`. This project keeps that plugin flow in the checkout: skills under [`.cursor/skills/`](.cursor/skills/), agents under [`.cursor/agents/`](.cursor/agents/), and the plugin guide under [`.cursor/docs/`](.cursor/docs/guide/README.md). The inbox verification skill remains [`verify-webhook-inbox`](.cursor/skills/verify-webhook-inbox/SKILL.md).

## Loop practiced here

The next change follows one sequence. Agents that open this project follow the same loop in [`AGENTS.md`](AGENTS.md).

1. Restate the goal. Use `/how`, `/why`, `/teach`, and `/recall` when the current code, the reason for a design, or prior context is unclear.
2. Name the data shape. Use `/architect` when the change crosses a function boundary. Write the tutorial before the API.
3. For a bug, reproduce it on the current packaged jar with [`verify-webhook-inbox`](.cursor/skills/verify-webhook-inbox/SKILL.md) and keep the JSON.
4. Write the failing unit or HTTP test first when that path is cheap. Run it and confirm it fails for the intended reason.
5. Implement against that shape.
6. Prove the change with unit tests, [`InboxApiIT`](src/test/java/study/webhook/http/InboxApiIT.java), and the live verification skill. Keep live proof even when the unit test is green.
7. Put the before-and-after JSON in the pull request.
8. Encode the lesson as a type, an ArchUnit rule, a test, a Feature Map entry, or a lock in [`scripts/lock-oracle.py`](scripts/lock-oracle.py).

The first runs implemented first, then added tests. Domain and use-case tests arrived after the HTTP suite. That order is the lesson this loop now prevents.

Read [pstack workflow examples](docs/workflow.md) for sequence diagrams of the four Part 2 examples.

## How the inbox carries the study

Each AI-development concern maps to a file in this project.

- The plugin flow lives in this checkout. [`poteto-mode`](.cursor/skills/poteto-mode/SKILL.md) routes a task. [`how`](.cursor/skills/how/SKILL.md), [`why`](.cursor/skills/why/SKILL.md), [`teach`](.cursor/skills/teach/SKILL.md), and [`recall`](.cursor/skills/recall/SKILL.md) recover context. [`architect`](.cursor/skills/architect/SKILL.md) names the shape before code that crosses a function boundary. Nested skills under `pstack/.cursor/skills/` stay scoped to this project.
- The verification skill is [`verify-webhook-inbox`](.cursor/skills/verify-webhook-inbox/SKILL.md). The CLI is `control-webhook-inbox`. The skill starts the packaged jar, drives HTTP, and writes JSON evidence under `artifacts/verify-webhook-inbox/`.
- The Feature Map is [`features/README.md`](.cursor/skills/verify-webhook-inbox/features/README.md). It lists health, ingest, query, and rate limit from the user path. The same journeys are `health-up`, `health-down`, `ingest-create`, `ingest-duplicate`, `ingest-conflict`, `ingest-invalid-source`, `ingest-invalid-delivery`, `ingest-missing-delivery`, `ingest-invalid-body`, `ingest-dry-run`, `query-list`, `query-filter`, `query-get`, `query-missing`, `query-malformed`, `query-invalid-source`, `query-restart`, `limit-allow`, `limit-deny`, and `limit-duplicate-free`. [`scripts/ci-live-verify.py`](scripts/ci-live-verify.py) drives that map on the packaged jar.
- The docs follow Diátaxis. Read the [inbox tutorial](README.md) to receive one webhook. Read [Verify a change](docs/howto-verify.md) to drive the live app. Look up routes in [HTTP reference](docs/reference.md). Read [Inbox design](docs/explanation.md) for the ingest rules. Read [pstack workflow examples](docs/workflow.md) for the Part 2 sequences.
- Architecture is a failing test. [`ArchitectureTest`](src/test/java/study/webhook/ArchitectureTest.java) keeps `domain`, `port`, `application`, `http`, `config`, and `infrastructure` in their package roles. The same class rejects `Optional` as a method parameter.
- Tests split by role. Domain tests call the types. Application tests mock `EventStore` and `RateLimiter`. Infrastructure tests cover `MongoEventStore` and `FixedWindowRateLimiter`. `./mvnw test` runs those unit and architecture tests. `./mvnw verify` also runs `InboxApiIT` against the embedded HTTP server.
- CI is [`.github/workflows/pstack.yml`](../.github/workflows/pstack.yml). On a `pstack/` change it starts MongoDB, runs `./mvnw verify`, and drives the packaged jar with `scripts/ci-live-verify.py`. [`scripts/lock-oracle.py`](scripts/lock-oracle.py) fails the run when those checks get weaker. [`scripts/check-ingest-race.py`](scripts/check-ingest-race.py) model-checks that two deliveries with the same source and `X-Delivery-Id` never store two events, and that a later retry returns the original event.

## What the runs taught

The first suite proved HTTP behavior. Domain and use-case tests came later, after the missing unit tests were visible. Application tests now mock the outbound ports and assert the calls.

Integration tests and the verification skill answer different questions. JUnit locks regression on each `./mvnw verify`. The skill drives the packaged jar and keeps JSON evidence from that process.

Local verification closes the coding loop. A UAT host or a deployed artifact is a later gate, after deploy.

A green compile missed path traversal on `X-Delivery-Id`. Live HTTP wrote files outside the source directory. [`DeliveryId`](src/main/java/study/webhook/domain/DeliveryId.java) now rejects path separators. The [ingest Feature Map](.cursor/skills/verify-webhook-inbox/features/ingest.md) records that invalid delivery id returns HTTP 400.

The verification CLI used to time `GET /events` with `measure-list` and write `measure-list.json`. That command timed whatever events were already stored, printed a hardcoded `limiterGuess`, and sat outside the Feature Map. Treat a timing from it as unverified. The command is retired. List proof stays on `query-list`, `query-filter`, `query-get`, `query-missing`, and `query-restart`.

Repeated architecture corrections became ArchUnit rules. The rules use closed package sets. Use cases call ports. HTTP calls use cases. A new outbound adapter belongs in `infrastructure`.

## Walk the study

Work from this directory. The Maven wrapper and the verification CLI live here.

1. Read this map.
2. Run the [inbox tutorial](README.md).
3. Start Docker. Run `./mvnw verify` with JDK 25. [Verify a change](docs/howto-verify.md) lists the expected test counts.
4. Drive the verification CLI from [Verify a change](docs/howto-verify.md).
5. Read the [Feature Map](.cursor/skills/verify-webhook-inbox/features/README.md).

## One verification contract

The Feature Map, [`scripts/ci-live-verify.py`](scripts/ci-live-verify.py), and the docs name the same journeys. `query-list` stores two events with two `receivedAt` values and requires newest-first order. `ingest-conflict` races two inserts and requires HTTP 409, then a retry that returns the original id. `query-restart` stops the process, launches it again on the same database, and reads the stored event. `health-down` stops MongoDB and requires HTTP 503 with `"status":"DOWN"`. `ingest-missing-delivery` posts with no `X-Delivery-Id` and requires HTTP 400. `ingest-invalid-body` posts a JSON array and requires HTTP 400. `query-malformed` reads a non-UUID event id and requires HTTP 400. `query-invalid-source` lists with `source=GitHub` and requires HTTP 400. [`scripts/lock-oracle.py`](scripts/lock-oracle.py) fails when a named journey, a required token, or the live script drifts.

After a product change, drive every named journey. A mapped behavior the app no longer does is a regression. Report it. Do not weaken the Feature Map to make the pass succeed.
