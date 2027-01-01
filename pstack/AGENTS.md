# Agent instructions

This project uses only pstack skills, docs, and verification. Do not apply skills from another strategy.

The pstack plugin holds the full skill set (`poteto-mode`, `/how`, `/why`, `/teach`, `/architect`). This checkout keeps the study loop and [`verify-webhook-inbox`](.cursor/skills/verify-webhook-inbox/SKILL.md), so an agent that opens this project without the plugin can still run that loop.

## Study loop

Work from this directory before you edit this project.

1. Restate the goal.
2. Understand the current code. Read the affected path before you change it.
3. Name the data shape. When the change crosses a function boundary, write the types and signatures first.
4. Implement against that shape.
5. Prove the change on the packaged jar with `verify-webhook-inbox`. A green compile is not proof.
6. Encode the lesson as a type, an ArchUnit rule, a test, or a Feature Map entry.

Read these before you start:

- Study map and lessons: [`STUDY.md`](STUDY.md)
- How to verify a change: [`docs/howto-verify.md`](docs/howto-verify.md)
- Verification skill: [`verify-webhook-inbox`](.cursor/skills/verify-webhook-inbox/SKILL.md)
- Workflow sequences: [`docs/workflow.md`](docs/workflow.md)
