# pstack workflow examples

The four examples below come from [The Complete Guide to pstack Part 2](https://x.com/poteto/status/2097732320606507506). Each one starts from a request and stops at the artifact that example delivers. Live proof uses [`verify-webhook-inbox`](../.cursor/skills/verify-webhook-inbox/SKILL.md), the [Feature Map](../.cursor/skills/verify-webhook-inbox/features/README.md), `./mvnw verify`, and JSON under `artifacts/verify-webhook-inbox/`.

These diagrams show the Part 2 sequences. The required change sequence lives in [`AGENTS.md`](../AGENTS.md) and [Verify a change](howto-verify.md). Write the failing unit or HTTP test first when that path is cheap. Keep live proof even when the unit test is green. Put the before-and-after JSON in the pull request.

Read [Inbox design](explanation.md) for the ingest rules. Read [Verify a change](howto-verify.md) for the commands that drive the live jar.

## Ambiguous bug

The request asks for hypotheses. The agent reads the code, the history, and the live process, then returns a report. A fix starts as a new task.

```mermaid
sequenceDiagram
    autonumber
    actor Human
    participant Mode as poteto-mode
    participant How as how
    participant Why as why
    participant Repo
    participant App as Inbox

    Human->>Mode: investigate why, do not change any code yet
    Mode->>Mode: restates the symptom and picks Investigation
    Mode->>How: how the subsystem runs today
    How->>Repo: reads the affected code path
    How-->>Mode: flow, types, and opaque points
    Mode->>Why: why this fails or changed
    Why->>Repo: commits, PRs, and the record
    Why-->>Mode: cited reason, inference marked
    Mode->>App: observes the process if the cause is still open
    App-->>Mode: logs, health, HTTP responses
    Mode-->>Human: what we know, data used, hypotheses
    Note over Human,Mode: the fix starts only if the human opens a new task
```

## New service boundary

The Part 2 example is rate limiting for webhooks. `/architect` grounds the design. Prototypes answer the open questions. You review the result before implementation.

```mermaid
sequenceDiagram
    autonumber
    actor Human
    participant Mode as poteto-mode
    participant Arch as architect
    participant Arena as arena
    participant Proto as prototype
    participant App as Inbox
    participant Repo

    Human->>Mode: add rate limiting, architect first, prototypes, review before proceeding
    Mode->>Arch: designs the boundary before code
    Arch->>Repo: how and why of current ingest
    Repo-->>Arch: owners, types, and rules that still hold
    Arch->>Arena: parallel sketches of types and signatures
    Arena-->>Arch: candidates and cross-judge
    Arch-->>Mode: chosen shape
    Mode->>Proto: open questions become throwaway sketches
    Proto->>App: drives each variant with control-webhook-inbox
    App-->>Proto: 201, 200, 429, Retry-After
    Proto-->>Mode: evidence and a recommendation
    Mode-->>Human: interface, tradeoffs, prototype proof
    Human->>Mode: proceeds with the accepted design
    Mode->>Repo: implements against the sketch
    Mode->>App: verify-webhook-inbox against the jar
    App-->>Mode: JSON evidence
    Mode->>Repo: opens the PR
```

## Multi-PR migration

The plan is the deliverable. Each PR ends in live proof. Execution starts after you say go.

```mermaid
sequenceDiagram
    autonumber
    actor Human
    participant Mode as poteto-mode
    participant Ctx as recall how why
    participant Proto as prototype
    participant Plan as plan
    participant Repo
    participant App as Inbox
    participant Forge as PR and CI

    Human->>Mode: plan the migration, small verifiable PRs, live checks
    Mode->>Ctx: recovers current state and the reason for the design
    Ctx-->>Mode: what exists and what must stay the same
    Mode->>Proto: closes open questions with throwaway code
    Proto->>App: measures current behavior
    App-->>Proto: baseline
    Mode->>Plan: one PR per verifiable unit
    Plan-->>Human: order, dependencies, proof for each PR
    Human->>Mode: go
    loop each PR in plan order
        Mode->>Repo: implements that slice
        Mode->>Repo: ./mvnw verify
        Mode->>App: verify-webhook-inbox
        App-->>Mode: slice evidence
        Mode->>Forge: opens the PR with the proof
        Forge-->>Mode: green checks
    end
    Mode-->>Human: PRs ready to merge
```

## Report with enough context

The thread already carries the problem. The agent reproduces it on the live process, fixes it when the bug exists on main, and shows the proof.

```mermaid
sequenceDiagram
    autonumber
    actor Human
    participant Mode as poteto-mode
    participant App as Inbox
    participant Repo
    participant Forge as PR and CI

    Human->>Mode: repro with verify-webhook-inbox, if it repros on main, fix and show proof
    Mode->>App: launch, doctor, Feature Map journey
    App-->>Mode: original failure as JSON
    alt repros on main
        Mode->>Repo: isolates the cause with runtime evidence
        Mode->>Repo: write the failing unit or HTTP test first when that path is cheap
        Mode->>Repo: smallest justified fix
        Mode->>App: repeats the same journey
        App-->>Mode: the original journey now passes
        Mode->>Repo: ./mvnw verify
        Mode->>Forge: opens the PR with before-and-after JSON
        Forge-->>Human: checks and evidence
    else does not repro
        Mode-->>Human: what was tried and why the result is inconclusive
    end
```
