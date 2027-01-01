# Agent instructions

This repository studies AI-assisted software development. The first completed case is the pstack webhook inbox in [`pstack/`](pstack/).

The pstack plugin holds the full skill set (`poteto-mode`, `/how`, `/why`, `/teach`, `/architect`). This checkout keeps the study loop and the verification skill, so an agent that opens the repo without the plugin can still run that loop.

## pstack study loop

Work from `pstack/` before you edit that project.

1. Restate the goal.
2. Understand the current code. Read the affected path before you change it.
3. Name the data shape. When the change crosses a function boundary, write the types and signatures first.
4. Implement against that shape.
5. Prove the change on the packaged jar with `verify-webhook-inbox`. A green compile is not proof.
6. Encode the lesson as a type, an ArchUnit rule, a test, or a Feature Map entry.

Read these before you start:

- Study map and lessons: [`pstack/STUDY.md`](pstack/STUDY.md)
- How to verify a change: [`pstack/docs/howto-verify.md`](pstack/docs/howto-verify.md)
- Verification skill: [`pstack/.cursor/skills/verify-webhook-inbox/SKILL.md`](pstack/.cursor/skills/verify-webhook-inbox/SKILL.md)
- Workflow sequences: [`pstack/docs/workflow.md`](pstack/docs/workflow.md)
