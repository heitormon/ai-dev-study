# Delivery identity is Source plus Delivery Id

Webhook senders retry. The inbox treats `(Source, Delivery Id)` as the identity of a **Delivery**. The first successful store returns HTTP 201. A later **Retry** returns HTTP 200 and the original **Stored Event**. A unique MongoDB index on `{ source, deliveryId }` is the store-level identity. Lookup before insert is an optimization and a **Rate Limit** guard. Two concurrent first posts can both miss the lookup; one insert wins and the other returns HTTP 409 so the sender can **Retry**.

## Considered Options

- Treat every POST as a new **Stored Event**. Rejected: retries would duplicate events.
- Use only `X-Delivery-Id` as identity. Rejected: two **Sources** may reuse the same sender key.
