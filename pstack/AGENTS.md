# Agent instructions

This project uses only pstack skills, docs, and verification. Do not apply skills from another strategy.

The pstack plugin holds the full skill set (`poteto-mode`, `/how`, `/why`, `/teach`, `/architect`, `/tdd`). This checkout keeps the study loop and [`verify-webhook-inbox`](.cursor/skills/verify-webhook-inbox/SKILL.md), so an agent that opens this project without the plugin can still run that loop.

## Study loop

Work from this directory before you edit this project.

1. Restate the goal.
2. Understand the current code. Read the affected path before you change it.
3. Name the data shape. When the change crosses a function boundary, write the types and signatures first.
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
- Workflow sequences: [`docs/workflow.md`](docs/workflow.md)

Feature Map maintenance runs once a day. After a product change, and on that daily pass, drive every named journey. A mapped regression is a failure. Do not weaken the Feature Map to make the pass succeed.
