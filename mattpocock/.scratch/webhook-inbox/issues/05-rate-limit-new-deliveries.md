# 05: Rate limit new deliveries

**What to build:** The sixth new delivery for one source in the window returns 429 with Retry-After. A retry of a stored delivery does not consume quota.

**Blocked by:** 02 Retry the same delivery

**Status:** ready-for-agent

- [x] Five new deliveries return 201
- [x] The sixth new delivery returns 429 and Retry-After
- [x] A retry of a stored delivery still returns 200 and a later new delivery still returns 201
