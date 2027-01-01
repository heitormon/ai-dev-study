# 03: Reject invalid source and delivery id

**What to build:** Invalid source or delivery id returns 400 and stores nothing.

**Blocked by:** 01 Receive a delivery and read the stored event

**Status:** ready-for-agent

- [x] Source `GitHub` returns 400
- [x] Delivery id `../escape-probe` returns 400
- [x] Unknown event UUID returns 404
