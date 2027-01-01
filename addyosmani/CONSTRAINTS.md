# Constraints

Last reviewed: 2027-01-01

Read this file before writing code. Do not weaken it to make a change pass.

## Floor (always enforced)

- No skipped or deleted tests without a reason in the commit message
- No unimplemented stubs
- No secrets in source
- Delivery id `../escape-probe` stays rejected in domain tests, HTTP tests, and live proof
- This file does not get weakened to make a change pass

## Enforced with numbers

| Dimension | Rule | Checked by | Runs at |
|-----------|------|-----------|---------|
| Unit tests | At least 5 executed tests | `./mvnw test` then `python3 scripts/quality-gate.py counts` | CI |
| HTTP tests | At least 8 `InboxApiIT` tests | `./mvnw verify` then `python3 scripts/quality-gate.py counts` | CI |
| Path probe | `../escape-probe` present in tests and live proof | `python3 scripts/quality-gate.py static` | every change, CI |
| Live proof | Packaged jar journeys pass | `python3 scripts/prove-inbox.py` | CI |

## Measured, not yet enforced

| Metric | Today | Direction |
|--------|-------|-----------|
| Unit tests | 5 | must not fall |
| InboxApiIT tests | 8 | must not fall |
