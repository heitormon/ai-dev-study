# Agent instructions

This project uses only pstack skills, docs, and verification. Do not apply skills from another strategy.

This checkout holds the pstack skill set under [`.cursor/skills/`](.cursor/skills/) and the plugin agents under [`.cursor/agents/`](.cursor/agents/). An agent that opens this project has `poteto-mode`, `/how`, `/why`, `/teach`, `/recall`, `/architect`, `/tdd`, and the rest of that flow, plus [`verify-webhook-inbox`](.cursor/skills/verify-webhook-inbox/SKILL.md).

## Study loop

Work from this directory before you edit this project.

1. Restate the goal. Use `/how`, `/why`, `/teach`, and `/recall` when the current code, the reason for a design, or prior context is unclear.
2. Understand the current code. Read the affected path before you change it.
3. Name the data shape. Use `/architect` when the change crosses a function boundary. Write the types and signatures first.
4. For a bug, reproduce it on the current packaged jar with `verify-webhook-inbox` and keep the JSON.
5. Write the failing unit or HTTP test first when that path is cheap. Run it and confirm it fails for the intended reason.
6. Implement against that shape.
7. Prove the change on the packaged jar with `verify-webhook-inbox`. Keep live proof even when the unit test is green. A green compile is not proof.
8. Put the before-and-after JSON in the pull request.
9. Encode the lesson as a type, an ArchUnit rule, a test, a Feature Map entry, or a lock in [`scripts/lock-oracle.py`](scripts/lock-oracle.py).

When a cheap unit or HTTP test does not exist, use the closest executable check and say why. Keep live proof on the packaged jar either way.

Read these before you start:

- Study map and lessons: [`STUDY.md`](STUDY.md)
- How to verify a change: [`docs/howto-verify.md`](docs/howto-verify.md)
- Verification skill: [`verify-webhook-inbox`](.cursor/skills/verify-webhook-inbox/SKILL.md)
- Plugin flow: [`poteto-mode`](.cursor/skills/poteto-mode/SKILL.md), [`how`](.cursor/skills/how/SKILL.md), [`why`](.cursor/skills/why/SKILL.md), [`teach`](.cursor/skills/teach/SKILL.md), [`recall`](.cursor/skills/recall/SKILL.md), [`architect`](.cursor/skills/architect/SKILL.md)
- Workflow sequences: [`docs/workflow.md`](docs/workflow.md)
