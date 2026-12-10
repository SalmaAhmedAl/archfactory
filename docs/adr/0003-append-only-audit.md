# ADR-0003: Append-only audit of AI actions

## Status

Accepted for the MVP demo.

## Context

A reviewer needs to show that a model was asked to score an ADR or draft code, without copying the prompt into a table that can be edited later.

## Decision

`audit_event` stores actor, action, module, target id, model name, status, and SHA-256 hashes of the input and output. `AuditEventStore` exposes `persist` and read queries only. A PostgreSQL trigger rejects `UPDATE` and `DELETE`. `AuditingAiGateway` writes one row for every model call, including retries and failures.

The ADR text, UI spec, plan, and code stub stay on their own tables because a human has to read them. Those tables are not the audit log.

## Alternatives

Application-level "please don't update" without a trigger. Rejected because a later repository method could call `delete`. Logging the raw prompt. Rejected because the audit table would become a second copy of sensitive drafts.

## Consequences

The audit row cannot be corrected in place. A mistake is a new row. Hashes let someone prove what was sent only if they still have the original text. The demo database user is a superuser, so grants alone would not stop them; the trigger does.
