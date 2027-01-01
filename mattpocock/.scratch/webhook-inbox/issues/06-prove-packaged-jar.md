# 06: Prove the packaged jar

**What to build:** Live proof drives the packaged jar through health, ingest, query, rate limit, restart, and health DOWN.

**Blocked by:** 03 Reject invalid source and delivery id, 04 List stored events newest first, 05 Rate limit new deliveries

**Status:** ready-for-agent

- [x] `./mvnw verify` passes
- [x] `python3 scripts/prove-inbox.py` drives the packaged jar and exits 0
- [x] Restart still returns a previously stored event
- [x] Health is not UP when MongoDB is unreachable
