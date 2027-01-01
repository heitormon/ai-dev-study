# Webhook inbox

This context receives webhook deliveries, stores one **Stored Event** per **Delivery**, and lets a client read those events back.

## Language

**Inbox**:
The service that accepts a **Delivery** and keeps the resulting **Stored Event**.
_Avoid_: webhook server, receiver, collector

**Source**:
The sender identity in the ingest path, such as `github`.
_Avoid_: provider, vendor, origin, tenant

**Delivery**:
One webhook post identified by a **Source** and a **Delivery Id**. A retry is the same **Delivery**, not a new one.
_Avoid_: request, message, webhook event, payload

**Delivery Id**:
The sender's idempotency key for a **Delivery**, carried in `X-Delivery-Id`.
_Avoid_: request id, event id, correlation id

**Stored Event**:
The inbox record created the first time a **Delivery** is accepted. Later retries return this same record.
_Avoid_: webhook, delivery, document, row

**Event Id**:
The inbox-assigned UUID of a **Stored Event**.
_Avoid_: delivery id, mongo id

**Retry**:
A later post of a **Delivery** the **Inbox** already stored. The **Retry** returns the original **Stored Event**.
_Avoid_: duplicate request, replay (when the meaning is a sender retry)

**Rate Limit**:
The cap on new **Deliveries** per **Source** inside a fixed window. A **Retry** does not consume the cap.
_Avoid_: throttle, quota (when the meaning is this window)
