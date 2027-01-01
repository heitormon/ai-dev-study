# 02: Retry the same delivery

**What to build:** A retry with the same source and delivery id returns 200 and the original stored event.

**Blocked by:** 01 Receive a delivery and read the stored event

**Status:** ready-for-agent

- [x] Second post of the same delivery returns 200
- [x] The event id matches the first response
- [x] A concurrent first-insert race returns 409, and a later retry returns 200
