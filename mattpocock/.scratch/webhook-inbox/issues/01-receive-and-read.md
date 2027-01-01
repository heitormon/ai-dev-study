# 01: Receive a delivery and read the stored event

**What to build:** A sender can post one webhook delivery and a client can read the stored event back by id.

**Blocked by:** None (can start immediately)

**Status:** ready-for-agent

- [x] First valid delivery returns 201 and a stored event
- [x] GET of that event id returns the same delivery id
- [x] Health reports UP when MongoDB answers
