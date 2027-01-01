# Todo: Webhook inbox

- [x] Task 1: Receive a delivery and read it back
  - Acceptance: POST returns 201; GET by id returns the same delivery id; health is UP
  - Verify: `InboxApiIT.firstDeliveryIsStoredAndReadable`, `healthReportsUp`
- [x] Task 2: Retry and concurrent conflict
  - Acceptance: retry returns 200 and the original id; race returns 409 then retry 200
  - Verify: `InboxApiIT.retryReturnsTheOriginalStoredEvent`, `concurrentFirstInsertReturnsConflictThenRetryReturnsOriginal`
- [x] Task 3: Reject invalid input
  - Acceptance: `GitHub` and `../escape-probe` return 400; unknown UUID returns 404
  - Verify: `InboxApiIT.invalidSourceAndDeliveryIdAreRejected`, `missingEventReturnsNotFound`
- [x] Task 4: List newest first
  - Acceptance: later event lists first; source filter stays on that source
  - Verify: `InboxApiIT.listReturnsNewestFirstAndFiltersBySource`
- [x] Task 5: Rate limit new deliveries
  - Acceptance: sixth new delivery returns 429 with Retry-After; retry stays free
  - Verify: `InboxApiIT.sixthNewDeliveryIsRateLimitedAndRetryStaysFree`
- [x] Task 6: Prove the packaged jar
  - Acceptance: live proof covers the SPEC.md success criteria, including restart and health DOWN
  - Verify: `python3 scripts/prove-inbox.py`

## Checkpoint: Complete

- [x] `./mvnw verify`
- [x] `python3 scripts/quality-gate.py`
- [x] `python3 scripts/prove-inbox.py`
