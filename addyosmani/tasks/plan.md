# Implementation Plan: Webhook inbox

Source spec: `SPEC.md`

## Overview

Deliver the study inbox as vertical HTTP slices: receive and read, retry, validation, list, rate limit, then live proof.

## Architecture Decisions

- HTTP is the public contract. Domain types parse untrusted input.
- `(source, X-Delivery-Id)` is the delivery identity, enforced by a unique MongoDB index.
- Rate limit applies only to new deliveries.
- Use cases stay free of Micronaut annotations. Config wires them.

## Task List

See `tasks/todo.md`.

## Risks and Mitigations

| Risk | Impact | Mitigation |
|------|--------|------------|
| Concurrent retries store two events | High | Unique index plus 409 and retry |
| Path-like delivery ids | High | Reject separators and keep `../escape-probe` in tests |
| Green compile without live proof | High | Drive the packaged jar in CI |

## Open Questions

None.
