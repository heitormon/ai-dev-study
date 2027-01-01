# Retries do not consume the Rate Limit

The **Rate Limit** applies only to new **Deliveries**. A **Retry** of a stored **Delivery** returns the original **Stored Event** without consuming quota. That choice keeps a sender from being locked out by its own retries. The window lives in process memory, so a restart clears it. **Stored Events** survive a restart in MongoDB.

## Considered Options

- Count every POST, including retries. Rejected: a burst of retries would 429 a sender that is only repeating a **Delivery** already stored.
