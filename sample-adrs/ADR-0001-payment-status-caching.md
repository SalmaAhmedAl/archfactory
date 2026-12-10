# ADR-0001: Cache payment-status lookups for the Harbor Pay merchant API

## Status

Proposed for review. This sample is synthetic. It is not an accepted decision.

## Context

Harbor Pay merchants poll `GET /merchant/payments/{paymentId}` during checkout. The handler reads the ledger on every call. During a sale the same payment is polled many times a minute, and the ledger read is now on the critical path of the merchant API.

The status payload contains:

- merchant id
- payment id
- status (`authorized`, `captured`, `failed`, `refunded`)
- amount and currency
- a masked customer reference (last 4 characters)

The API is multi-tenant. Each merchant may only see their own payments. This ADR covers the merchant-facing read path only, not capture, refund, or webhook delivery.

The team wants a short-lived cache so repeated polls do not hit the ledger. Harbor Pay here is a fictional company. No real customer, card, or account data appears in this document.

## Decision

Put a Redis cache in front of the ledger read. The cache key is the payment id. Entries expire after 30 seconds. On a cache miss, read the ledger and store the status payload. The merchant API returns the cached JSON as-is.

## Alternatives

1. No cache. Keep reading the ledger. This is correct and simple, and it is what we do today. It does not address the poll load, so it was set aside for the sale-week traffic we expect.
2. Cache inside the API process with a local map. This avoids a new component, but each API instance would have its own view of status and a deploy would drop the cache. We set it aside because the merchant API runs more than one instance.
3. Ask merchants to stop polling and use webhooks only. Better in the long run, but the current merchant contracts require the poll endpoint through the next quarter.

## Trade-offs

We trade a bounded amount of staleness for fewer ledger reads. A status that changes in the ledger can be invisible until the 30 second entry expires. Operators lose a single place to inspect the value the merchant saw, unless we log cache hits. We take on Redis as a dependency that the API now needs at read time.

## Security

Security will be handled later by the platform team. The cache key is the payment id. We do not expect this to be a problem because the API is internal.

## Non-functional requirements

The endpoint should be fast and the cache should be reliable enough for production.

## Consequences

If this proposal is accepted later by a human, the merchant API gains a cache and a new failure mode when Redis is down. This sample leaves that behavior unspecified on purpose. ArchFactory must not treat this ADR as accepted until a reviewer approves the review.
