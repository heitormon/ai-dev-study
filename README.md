# AI development study

This repository studies AI-assisted software development. It builds the same webhook inbox three times. Each build follows one agentic programming strategy. The study then compares those strategies.

The three projects are:

1. poteto pstack, from [cursor/plugins pstack](https://github.com/cursor/plugins/tree/main/pstack). The inbox for this strategy is in [`pstack/`](pstack/).
2. Matt Pocock skills, from [mattpocock/skills](https://github.com/mattpocock/skills).
3. Addy Osmani agent-skills, from [addyosmani/agent-skills](https://github.com/addyosmani/agent-skills).

The inbox receives a webhook, stores one event per delivery, and returns that event on retry. Each project implements that use case. The comparison looks at how each strategy plans the work, writes the code, proves the result, and leaves checks for the next change.

Each project keeps its own study notes. pstack is the first completed case. Read the [pstack study](pstack/STUDY.md) for the sources, the loop, and the lessons from that build. Run the inbox from the [pstack tutorial](pstack/README.md). Each project uses only its own skills, docs, and verification. See [AGENTS.md](AGENTS.md). Agents that change `pstack/` follow [pstack/AGENTS.md](pstack/AGENTS.md).

## Comparison

The next two projects repeat the inbox with [mattpocock/skills](https://github.com/mattpocock/skills) and [addyosmani/agent-skills](https://github.com/addyosmani/agent-skills). After those builds, each project will keep its own study notes. The study then compares the three strategies on the same use case.
