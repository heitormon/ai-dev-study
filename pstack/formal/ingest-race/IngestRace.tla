---------------------------- MODULE IngestRace ----------------------------
(*
  Two concurrent POST /webhooks/{source} deliveries share one source and one
  X-Delivery-Id. After both finish, the client retries that same pair.

  Each indivisible step is one call in the current code:

  - FindByDelivery: IngestWebhook.execute calls EventStore.findByDelivery.
    MongoEventStore.findByDelivery uses events.find(...).first().
  - CheckQuota: IngestWebhook.execute calls RateLimiter.check only after a miss.
  - SaveNew: IngestWebhook.execute builds a StoredEvent and calls saveNew.
    MongoEventStore.saveNew inserts one document. When UniqueIndex is TRUE,
    the unique { source, deliveryId } index from ensureIndexes rejects a
    second insert and saveNew throws DuplicateDeliveryException.
  - HTTP: WebhookController maps Accepted to 201 and Duplicate to 200.
    DuplicateDeliveryExceptionHandler maps the conflict to 409.

  UniqueIndex = TRUE is MongoEventStore as it stands.
  UniqueIndex = FALSE is the variant that drops that unique index.
*)
EXTENDS Naturals, Sequences, TLC

CONSTANT UniqueIndex

ASSUME UniqueIndex \in BOOLEAN

Racers == {"first", "second"}
Retry == "retry"
Requests == Racers \cup {Retry}

None == "none"

VARIABLES stored, pc, outcome, returnedId

vars == <<stored, pc, outcome, returnedId>>

Init ==
    /\ stored = << >>
    /\ pc = [r \in Requests |-> IF r = Retry THEN "waiting" ELSE "lookup"]
    /\ outcome = [r \in Requests |-> None]
    /\ returnedId = [r \in Requests |-> None]

FindByDelivery(r) ==
    /\ r \in Requests
    /\ pc[r] = "lookup"
    /\ IF stored = << >>
         THEN /\ pc' = [pc EXCEPT ![r] = "quota"]
              /\ UNCHANGED <<stored, outcome, returnedId>>
         ELSE /\ pc' = [pc EXCEPT ![r] = "done"]
              /\ outcome' = [outcome EXCEPT ![r] = "duplicate"]
              /\ returnedId' = [returnedId EXCEPT ![r] = Head(stored)]
              /\ UNCHANGED stored

CheckQuota(r) ==
    /\ r \in Requests
    /\ pc[r] = "quota"
    \* Bound: two new deliveries sit under the default window of 5, so both
    \* RateLimiter.check calls allow. Both racers can still spend quota.
    /\ pc' = [pc EXCEPT ![r] = "insert"]
    /\ UNCHANGED <<stored, outcome, returnedId>>

SaveNew(r) ==
    /\ r \in Requests
    /\ pc[r] = "insert"
    /\ IF UniqueIndex /\ stored # << >>
         THEN /\ pc' = [pc EXCEPT ![r] = "done"]
              /\ outcome' = [outcome EXCEPT ![r] = "conflict"]
              /\ UNCHANGED <<stored, returnedId>>
         ELSE /\ stored' = Append(stored, r)
              /\ pc' = [pc EXCEPT ![r] = "done"]
              /\ outcome' = [outcome EXCEPT ![r] = "accepted"]
              /\ returnedId' = [returnedId EXCEPT ![r] = r]

StartRetry ==
    /\ pc[Retry] = "waiting"
    /\ \A r \in Racers : pc[r] = "done"
    /\ pc' = [pc EXCEPT ![Retry] = "lookup"]
    /\ UNCHANGED <<stored, outcome, returnedId>>

Done ==
    /\ \A r \in Requests : pc[r] = "done"
    /\ UNCHANGED vars

Next ==
    \/ \E r \in Requests :
         FindByDelivery(r) \/ CheckQuota(r) \/ SaveNew(r)
    \/ StartRetry
    \/ Done

Spec == Init /\ [][Next]_vars

TypeOK ==
    /\ UniqueIndex \in BOOLEAN
    /\ stored \in Seq(Requests)
    /\ pc \in [Requests -> {"waiting", "lookup", "quota", "insert", "done"}]
    /\ outcome \in [Requests -> {None, "accepted", "duplicate", "conflict"}]
    /\ returnedId \in [Requests -> Requests \cup {None}]

\* Two deliveries with the same source and X-Delivery-Id never store two events.
AtMostOneEvent ==
    Len(stored) <= 1

\* A later retry returns the original event.
RetryReturnsOriginal ==
    pc[Retry] /= "done"
    \/ /\ Len(stored) = 1
       /\ outcome[Retry] = "duplicate"
       /\ returnedId[Retry] = Head(stored)

=============================================================================
