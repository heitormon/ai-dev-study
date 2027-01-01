# Matt Pocock skills study

This project is the Matt Pocock skills case in the [AI development study](../README.md). The artifact is the same webhook inbox as the pstack case. The build followed [mattpocock/skills](https://github.com/mattpocock/skills).

## Sources

- [mattpocock/skills README](https://github.com/mattpocock/skills)
- Main flow in [`ask-matt`](https://github.com/mattpocock/skills/blob/main/skills/engineering/ask-matt/SKILL.md): grill-with-docs, to-spec, to-tickets, implement, tdd, code-review, pr
- [`tdd`](https://github.com/mattpocock/skills/blob/main/skills/engineering/tdd/SKILL.md), [`domain-modeling`](https://github.com/mattpocock/skills/blob/main/skills/engineering/domain-modeling/SKILL.md), [`writing-for-agents`](https://github.com/mattpocock/skills/blob/main/skills/productivity/writing-for-agents/SKILL.md)

## Planning

The assignment locked the use case: receive a webhook, store one event per delivery, return that event on retry. There was no live grilling partner, so the design tree was resolved against the study brief and the shared HTTP contract.

Settled terms live in [`GLOSSARY.md`](GLOSSARY.md): **Inbox**, **Source**, **Delivery**, **Delivery Id**, **Stored Event**, **Retry**, **Rate Limit**.

Hard-to-reverse decisions:

- [`docs/adr/0001-delivery-identity-is-source-and-delivery-id.md`](docs/adr/0001-delivery-identity-is-source-and-delivery-id.md)
- [`docs/adr/0002-retries-do-not-consume-rate-limit.md`](docs/adr/0002-retries-do-not-consume-rate-limit.md)

The spec is [`.scratch/webhook-inbox/spec.md`](.scratch/webhook-inbox/spec.md). Tickets are tracer-bullet slices under [`.scratch/webhook-inbox/issues/`](.scratch/webhook-inbox/issues/). The public test seam is HTTP. Domain types are a second seam for parse rules. The **Inbox** module is the deep application interface: `receive`, `find`, and `list`.

Local markdown was the issue tracker because this run was not asked to open GitHub issues for the slices.

## Code

The first HTTP test, `firstDeliveryIsStoredAndReadable`, failed with HTTP 404 before any controller existed. Implementation then added domain types, the **Inbox** module, MongoDB storage, HTTP adapters, and the remaining HTTP journeys.

Code uses the glossary: a retry returns the original **Stored Event**; the rate limiter counts new **Deliveries** only.

## Proof

- Red: `InboxApiIT.firstDeliveryIsStoredAndReadable` errored with `HttpClientResponseException: Not Found`.
- Green: `./mvnw verify` runs domain tests, **Inbox** tests, and `InboxApiIT`.
- Live: `python3 scripts/prove-inbox.py` drives the packaged jar through health UP, create, read back, retry, invalid source, `../escape-probe`, newest-first list, missing id, concurrent 409, rate limit, restart, and health not UP when MongoDB is unreachable.

That live bar covers every current pstack Feature Map journey and also drives newest-first order, the 409 race, restart, and health DOWN.

## Leftover checks

- `./mvnw verify` and `scripts/prove-inbox.py` in [`.github/workflows/mattpocock.yml`](../.github/workflows/mattpocock.yml)
- Glossary and ADRs for the next change
- HTTP tests at the public seam, including the path-traversal probe
- No lock script that fails when a test or journey is deleted
- Grilling still needs a human when the next change is ambiguous
