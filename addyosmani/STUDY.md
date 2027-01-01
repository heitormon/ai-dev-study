# Addy Osmani agent-skills study

This project is the Addy Osmani agent-skills case in the [AI development study](../README.md). The artifact is the study webhook inbox. The build followed [addyosmani/agent-skills](https://github.com/addyosmani/agent-skills).

## Sources

- [agent-skills README](https://github.com/addyosmani/agent-skills)
- [`using-agent-skills`](https://github.com/addyosmani/agent-skills/blob/main/skills/using-agent-skills/SKILL.md)
- [`spec-driven-development`](https://github.com/addyosmani/agent-skills/blob/main/skills/spec-driven-development/SKILL.md)
- [`constraint-driven-development`](https://github.com/addyosmani/agent-skills/blob/main/skills/constraint-driven-development/SKILL.md)
- [`planning-and-task-breakdown`](https://github.com/addyosmani/agent-skills/blob/main/skills/planning-and-task-breakdown/SKILL.md)
- [`test-driven-development`](https://github.com/addyosmani/agent-skills/blob/main/skills/test-driven-development/SKILL.md)
- [`api-and-interface-design`](https://github.com/addyosmani/agent-skills/blob/main/skills/api-and-interface-design/SKILL.md)
- [`security-and-hardening`](https://github.com/addyosmani/agent-skills/blob/main/skills/security-and-hardening/SKILL.md)
- [comparison page](https://github.com/addyosmani/agent-skills/blob/main/docs/comparison.md)

## Planning

`using-agent-skills` routed this greenfield inbox to spec-driven development, then constraints, then planning.

Assumptions recorded before the spec: same HTTP use case as the study, Micronaut plus MongoDB so the comparison stays on strategy rather than stack, no sender authentication.

[`SPEC.md`](SPEC.md) covers objective, commands, structure, style, testing, and boundaries. [`CONSTRAINTS.md`](CONSTRAINTS.md) records the floor, test-count floors, and the `../escape-probe` lock. [`tasks/plan.md`](tasks/plan.md) and [`tasks/todo.md`](tasks/todo.md) split the work into vertical slices.

The spec skill asks to stop for human approval. This run treated the study assignment as that approval, because the use case was already locked.

## Code

HTTP adapters call `IngestWebhook`, `FindEvent`, and `ListEvents`. Domain types parse source, delivery id, and event id. MongoDB stores events. The unique `{ source, deliveryId }` index is the idempotency key. Concurrent insert conflict returns 409.

Security work treated webhook input as hostile: source pattern, delivery-id path separators, JSON object body, and rate limit.

## Proof

- `./mvnw verify` runs unit tests and `InboxApiIT`.
- `python3 scripts/quality-gate.py` fails if required tests, the path probe, or test-count floors disappear.
- `python3 scripts/prove-inbox.py` drives the packaged jar through health UP, create, read back, retry, invalid source, `../escape-probe`, newest-first list, missing id, concurrent 409, rate limit, restart, and health not UP when MongoDB is unreachable.

Proof for this case is `./mvnw verify`, `scripts/quality-gate.py`, and that packaged-jar script. The next change stays on `SPEC.md`, `CONSTRAINTS.md`, and those checks.

## Leftover checks

- CI workflow [`.github/workflows/addyosmani.yml`](../.github/workflows/addyosmani.yml) runs static gate, verify, counts, and live proof
- `CONSTRAINTS.md` and `quality-gate.py` for the next change
- Spec success criteria
- Definition of Done still needs a human review before merge
- Constraint interview was not live; floors were taken from this build's suite
