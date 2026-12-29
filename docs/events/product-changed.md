# Event contract: `product-changed`

Describes the current state of a product after it changes, so that consumers can keep a local copy.

## 1. Topic and delivery

| Setting | Value |
|---|---|
| Topic | `product-changed` |
| `cleanup.policy` | `compact` |
| Partitions | 3 |
| Replication factor | 1 (local environment only) |
| Key | Product id, as a string |
| Value | UTF-8 JSON, or `null` for a deletion |

- **At-least-once:** the same event can arrive more than once.
- **Ordered per key:** events for one product are ordered. There is no order across products.
- **Eventually consistent:** a consumer's copy can lag behind the catalog.
- **Compacted:** older events for a key can be removed. Consumers must not expect to see every change.

## 2. Message value

Each event carries the full set of fields below, not only the changed ones.

| Field | Type | Required | Meaning |
|---|---|---|---|
| `schemaVersion` | integer | yes | Contract version. Always `1`. |
| `eventId` | string (UUID) | yes | Unique id of this event. A redelivery keeps the same id. |
| `occurredAt` | string (ISO-8601, UTC) | yes | When the change happened. Do not use it for ordering. |
| `productId` | string | yes | Product id. Equals the message key. |
| `sku` | string | yes | Stock keeping unit. |
| `name` | string | yes | Product name. |
| `price` | object | yes | Current price. |
| `price.amount` | string | yes | Decimal number as a string, to avoid rounding errors. |
| `price.currency` | string | yes | ISO 4217 currency code, for example `USD`. |
| `categoryId` | string | yes | Id of the product's category. |
| `status` | string | yes | `DRAFT`, `ACTIVE` or `ARCHIVED`. |
| `version` | integer (64-bit) | yes | Version of the product after this change. |

### Example

Key: `3f6c2a9e-8b14-4d2a-9c57-1e0f7a4b6d21`

```json
{
  "schemaVersion": 1,
  "eventId": "b7e1d4c2-5a39-4f68-9d0b-2c8a6e51f3a7",
  "occurredAt": "2026-12-29T07:44:00Z",
  "productId": "3f6c2a9e-8b14-4d2a-9c57-1e0f7a4b6d21",
  "sku": "KB-MECH-087",
  "name": "Mechanical Keyboard 87",
  "price": {
    "amount": "19.99",
    "currency": "USD"
  },
  "categoryId": "a1d9f0b3-6c42-4e7a-8f15-93b2c4d5e6f7",
  "status": "ACTIVE",
  "version": 4
}
```

## 3. Deletion

A deleted product is published as a **tombstone**: the key is the product id and the value is `null`.

On a tombstone, a consumer must remove its local copy. If it has no copy, it does nothing. A tombstone has no `version`, so the version rule does not apply to it.

Compaction eventually removes tombstones too (`delete.retention.ms`, 24 hours by default). A consumer that falls further behind than this may miss a deletion. It must then clear its local copy and rebuild from the earliest offset.

## 4. Consumer rules

1. Apply an event only if its `version` is greater than the stored one, or if there is no local copy.
2. Versions increase but are **not consecutive**: some product changes, such as image changes, raise the version without producing an event. Never require `+1`.
3. Events are published for products in **all** statuses, including `DRAFT`. Each consumer decides what to ignore.
4. Be ready to consume from the earliest offset. A new service builds its copy this way.
5. Ignore unknown fields.

## 5. Evolution rules

- Only add optional fields.
- Never rename or remove a field, or change its meaning.
- A breaking change requires either a new topic (for example `product-changed-v2`) or a higher `schemaVersion`, in both cases with a transition period.

## 6. Deliberately excluded

Description, attributes, images and creation timestamps. They can be added later as optional fields.