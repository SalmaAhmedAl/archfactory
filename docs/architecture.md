# ArchFactory architecture

ArchFactory is a modular monolith for a fintech Architecture & R&D demo. One Spring Boot process owns review, generative UI, the software-factory loop, approval, and audit. An Angular app is the only UI. The model is a local Ollama process reached only through the AI gateway.

```mermaid
flowchart LR
  User[Architect] --> UI[Angular UI]
  UI --> API[Spring Boot modular monolith]
  API --> AI[AI gateway]
  AI --> Ollama[Ollama llama3.1 local]
  API --> PG[(PostgreSQL + pgvector)]
  API --> ADO[Azure DevOps client]
  API --> GL[GitLab client]
  API --> Audit[Append-only audit_event]
  ADO -. mock .-> Samples[sample-data]
  GL -. simulated .-> Draft[Draft MR record]
```

## Modules

| Package | Responsibility |
| --- | --- |
| `ai` | The only code that calls the model. `OllamaAiGateway` uses Spring AI. `AuditingAiGateway` hashes every call. |
| `review` | Loads the placeholder checklist, scores an ADR, stores the review as `PENDING_APPROVAL`. |
| `genui` | Asks for a UI spec, validates it against the JSON Schema and an allow-list, stores versions. |
| `factory` | Work item, plan, Java stub, ADR draft, simulated draft merge request. |
| `approval` | The only way to move an artifact to `APPROVED` or `REJECTED`. |
| `audit` | Insert and read of `audit_event`. No update or delete method. |
| `integration.ado` | `MockAdoWorkItemClient` by default. `RestAdoWorkItemClient` is a non-calling stub. |
| `integration.gitlab` | `SimulatedGitLabClient` by default. `RestGitLabClient` is a non-calling stub. There is no merge operation. |

## What is stored

Domain tables keep the ADR, the UI spec, the plan, the code stub, and the ADR draft, because a person has to read them. `audit_event` stores SHA-256 hashes of model input and output, never the raw prompt. `adr_embedding.embedding` is a `vector(768)` column left null until a local embedding model is added.

## Human gate

`POST /api/reviews`, spec generation, and the factory pipeline never set `APPROVED`. `POST /api/approvals/{type}/{id}` is the only finalize path. Rejecting or approving a factory run does not merge the simulated merge request and does not deploy.

## Arabic summary

ArchFactory تطبيق واحد مقسّم إلى وحدات. النموذج يعمل محليًا عبر Ollama فقط. لا يُعتمد أي ناتج إلا بعد موافقة إنسان، ولا يوجد دمج أو نشر.
