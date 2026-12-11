# ADEMark integration plan for ArchFactory

This document is a design and rollout plan only. It does not change runtime behavior. The Angular screens, Spring Boot modules, Flyway `V1__init.sql`, `docker-compose.yml`, and the human approval gate stay as they are until a later implementation change.

The plan is grounded in the repository as it exists on `main`: a modular monolith (`com.archfactory`), a local Ollama model reached only through `AiGateway`, PostgreSQL 16 with pgvector, an append-only `audit_event` table, and an Angular app whose routes are Generative UI, Factory, ADR review, and Audit.

ADEMark (ademark.dev) is the inspiration for an automated factory loop and a side-by-side model comparison. It is not a dependency. ArchFactory does not call ADEMark, and this plan does not add that call.

The existing architecture note lives at [overview.md](overview.md). It moved from `docs/architecture.md` so this directory could exist. Its wording is unchanged. Product decisions for the MVP remain [ADR-0001](../adr/0001-modular-monolith.md), [ADR-0002](../adr/0002-local-only-ai.md), and [ADR-0003](../adr/0003-append-only-audit.md).

---

## English

### Revision: five capabilities

The approved order is now five capabilities, not three. Build and explain them in this order:

1. **Automated software factory pipeline** on the local model, including the flagged webhook.
2. **Multi-model router and ADEMark-style benchmark dashboard**, with external providers blocked unless both approval flags are on.
3. **ArchFactory as a benchmark subject.** Every factory ADR is written to `benchmark_result` with subject `ArchFactory`, beside the other models, so the board is a history of governance scores.
4. **Closed-loop adaptive router.** Routing mode `auto` reads those scores and schema pass rates and selects the best currently approved model. No history falls back to local Ollama. The choice and the score basis are hashed into `audit_event` and shown by `GET /api/ai/routing`.
5. **Read-only Cursor MCP**, off unless `ARCHFACTORY_MCP_ENABLED=true`.

Self-benchmarking comes after the board exists, because it writes the same tables. The adaptive router comes after scores exist, because it only reads them. MCP is last because it exposes checklist text, scores, the ArchFactory trend, and the recommendation, and it must not be a write API.

```mermaid
flowchart TD
  Auto["POST /api/factory/runs/automated"] --> Loop["Load, draft, review, metrics, simulated MR"]
  Hook["POST /api/factory/webhooks/work-item\nflag off"] --> Loop
  Loop --> Pending["PENDING_APPROVAL"]
  Loop --> Self["benchmark_result subject ArchFactory"]
  Bench["POST /api/benchmarks"] --> Rows["benchmark_result per model"]
  Self --> Rows
  Rows --> Board["Benchmark screen and Gen UI allow-list"]
  Rows --> AutoRoute["Routing mode auto"]
  AutoRoute --> Local["Default local Ollama when history is empty"]
  AutoRoute --> Block["External call blocked unless both flags"]
  MCP["POST /mcp flag off"] --> Read["checklist, readonly score, trend, routing"]
```

Schema impact, in `V2__factory_metrics_and_benchmark.sql` only: nullable metric columns on `factory_run`, plus `benchmark_run` and `benchmark_result`. `audit_event` is not updated. `adr_embedding` stays null. V1 is not edited.

Rollout flags that stay off in `.env.example` and Compose: `ARCHFACTORY_ALLOW_EXTERNAL_PROVIDERS`, `ARCHFACTORY_WEBHOOKS_ENABLED`, `ARCHFACTORY_MCP_ENABLED`. `ARCHFACTORY_AI_ROUTING_MODE` stays `default`.

Extra risk: the adaptive router can change which local model drafts the next ADR without a person picking it. It still cannot approve, merge, or call an unapproved external provider. A bad feedback loop is visible on the Benchmark screen and in the routing rationale. Estimated tokens stay labeled. Webhook HMAC remains `TODO(real-integration)`.

### 1. Priority order and reasoning

Build the three additions in this order:

1. **Automated software factory pipeline**, on the local model the demo already uses.
2. **Multi-model router and ADEMark-style benchmark dashboard**, with every external provider refused unless an explicit approval flag is on.
3. **Optional read-only Cursor MCP endpoint**, off unless `ARCHFACTORY_MCP_ENABLED` is set.

That order is the one that a person can demo on the current Factory screen first, and the one that adds the fewest new trust boundaries before the older ones are closed.

**Why the automated pipeline is first.** The ten-minute script and the three-day plan already walk the same story in two manual parts. Day 2 starts `POST /api/factory/runs` for `WI-1042` and watches `FactoryPipeline` run `FETCH_WORK_ITEM`, `GENERATE_PLAN`, `GENERATE_CODE`, `GENERATE_ADR`, and `OPEN_DRAFT_MR`. Day 3 is a separate click, `POST /api/factory/runs/{id}/submit-review`, which calls `ReviewService.create` and stores an `adr_review` row at `PENDING_APPROVAL`. Joining those two calls is the ADEMark-style loop an audience can see: one button, the checklist scores appear, the simulated draft URL appears, and the run stops on the approval bar that `FactoryPage` already renders. The code path stays inside packages that exist today (`factory`, `review`, `ai`, `audit`, `approval`, `integration.ado`, `integration.gitlab`). The model is still the local `llama3.1:8b` from `ARCHFACTORY_AI_MODEL`. The webhook that could accept an untrusted body stays off. Nothing in this phase contradicts ADR-0002.

**Why the router and benchmark are second.** A comparison is only meaningful after the task is stable. The task is the factory loop plus the checklist in `backend/src/main/resources/checklists/default-adr-checklist.json` (`context`, `alternatives`, `tradeoffs`, `security`, `nfrs`, scores 0–5). Building the benchmark first would either invent a second scoring path or freeze the comparison against the manual review API and then redo it when the pipeline changes. The router is also the first design that can leave the machine. ADR-0002 says a hosted model is out of bounds for this demo, `GuardrailTest.onlyTheOllamaGatewayTalksToAModel` rejects a second model client, and `pom.xml` must not gain a hosted-provider SDK. Shipping the router before the pipeline would spend the risk budget on a screen that the current demo script does not need. Shipping it second lets the dashboard compare local Ollama models, and a deterministic dry-run, while `ARCHFACTORY_ALLOW_EXTERNAL_PROVIDERS` stays `false`.

**Why the MCP endpoint is last.** Cursor is a developer tool, not the architect demo. The home page, `FactoryPage`, `ReviewPage`, and `GenUiPage` never need it. An MCP server is a new listener on the same Spring Boot process that `docker-compose.yml` publishes on port 8080 in the `app` profile. The data it would return includes checklist text and review comments, and `adr_review.adr_markdown` plus `factory_run.code_stub` are full text by design (ADR-0003). Exposing that before the benchmark tables exist means the tool surface would change again. A read-only flag-off endpoint is still a security review. It waits until the reads are stable.

**What this order refuses.** It does not turn on external providers to make the first demo look more like ADEMark. It does not auto-approve, auto-merge, or deploy in order to "finish" the loop. `GitLabClient` has no merge method. `FactoryRun.complete` sets `PENDING_APPROVAL`. `ApprovalService` is the only writer of `APPROVED` and `REJECTED`. Those facts stay true in every phase.

### 2. End-to-end data flow

#### 2.1 What exists today

`POST /api/factory/runs` with `{ "workItemId": "WI-1042" }` is handled by `FactoryController.start`. `FactoryService.start` loads the work item through `AdoWorkItemClient` (the `mock` default is `MockAdoWorkItemClient`, reading `sample-data/ado/work-items.json`), inserts a `factory_run` row at `RUNNING`, and hands the id to the `factoryExecutor` bean from `FactoryConfiguration`. `FactoryPipeline.run` then:

1. Loads the work item again and appends audit action `FACTORY_FETCH_WORK_ITEM`.
2. Calls `AiGateway.complete` for `FACTORY_PLAN`, `FACTORY_CODE`, and `FACTORY_ADR`. `AuditingAiGateway` wraps the delegate and asks `AuditSink` to store SHA-256 hashes, not the prompt.
3. Opens a draft through `GitLabClient.openDraft`. The default `SimulatedGitLabClient` returns a URL on `gitlab.example.invalid` containing `SIMULATED-`, with `draft=true` and `merged=false`. The pipeline throws if that check fails.
4. Returns `DecisionStatus.PENDING_APPROVAL`. `FactoryService` copies the plan, stub, ADR draft, and MR fields onto the row and appends `FACTORY_RUN_READY`.

The review is not part of that method. `POST /api/factory/runs/{id}/submit-review` is a second request. Scoring uses `ChecklistLoader` (`default-adr-checklist`, version `0.1.0-placeholder`), `ReviewPrompts`, and `ReviewResponseValidator`. A valid score is stored by `AdrReview.pending`. `adr_embedding.embedding` stays null. The vector column is `vector(768)` and is marked `TODO(real-integration)`.

There is no webhook, no benchmark table, no model router, and no MCP endpoint.

#### 2.2 Proposed automated loop

Keep `POST /api/factory/runs` and `FactoryPipeline.run` exactly as they are, so `FactoryPipelineTest` and the Day 2 script keep the five current steps. Add a second entry point, `POST /api/factory/runs/automated`, with the same body (`workItemId`, max 40 characters). `FactoryPage` gains a second button beside "Start factory run". The existing button stays.

The automated method runs in `factoryExecutor` and stops itself. It does not call `ApprovalService`. Proposed step names, in order:

| Step | Uses | Result on the run |
| --- | --- | --- |
| `FETCH_WORK_ITEM` | `AdoWorkItemClient.getWorkItem` | Title copied onto `factory_run`, as today |
| `GENERATE_PLAN` | `AiGateway`, action `FACTORY_PLAN` | `plan_markdown` kept, so the Factory screen still has a plan |
| `GENERATE_CODE` | `AiGateway`, action `FACTORY_CODE` | `code_stub`, still prefixed with `FactoryPipeline.CODE_HEADER` |
| `GENERATE_ADR` | `AiGateway`, action `FACTORY_ADR` | `adr_draft`, still prefixed with `FactoryPipeline.ADR_BANNER` |
| `REVIEW_ADR` | `ReviewService.create` | `linked_review_id` set; the review row is its own `PENDING_APPROVAL` |
| `RECORD_METRICS` | Clock and gateway usage | Numeric columns on `factory_run` (section 3.3); audit hash of the metric line |
| `OPEN_DRAFT_MR` | `GitLabClient.openDraft` | `mr_url`, `mr_label`, `branch_name`; still an unmerged draft |

The run then sits at `PENDING_APPROVAL` with the stub, the ADR draft, the linked review (scores and comments), the metrics, and the simulated MR link. `GET /api/factory/runs/{id}` is still how the page polls. `DecisionStatus` does not gain a new value. `RUNNING` means the executor is in progress. `FAILED` means a step threw. `PENDING_APPROVAL` means the machine stopped and a person must use `POST /api/approvals/FACTORY_RUN/{id}`.

Approving the factory run must not approve the linked review. `ApprovalTargetType` is `REVIEW`, `GENUI_SPEC`, or `FACTORY_RUN`, and `ApprovalService.decideRun` only changes that run. The linked review stays on its own gate, `POST /api/approvals/REVIEW/{id}`. The UI should show both, and the link to `/review?id=` that the Factory page already knows how to render.

Pass and fail in this loop are not a hidden score cutoff. The checklist has no pass threshold today, and a low `security` score is a demo feature of `sample-adrs/ADR-0001-payment-status-caching.md`, not a reason for the pipeline to reject itself. Proposed meaning:

- **Pipeline status.** `PENDING_APPROVAL` if every step finished. `FAILED` if the work item is missing, the model is unavailable, the review JSON is still invalid after the existing two attempts, or the MR is not an unmerged draft.
- **Schema reliability.** The review passed `ReviewResponseValidator`. That bit is a metric. It is not `APPROVED`.
- **Governance score.** `adr_review.overall_score` and the five item scores. Advisory. The human decides.

#### 2.3 Webhook trigger

Proposed route: `POST /api/factory/webhooks/work-item`.

The route is not registered unless `ARCHFACTORY_WEBHOOKS_ENABLED=true`. The default is `false`, including in `docker-compose.yml` under the `app` profile. When the flag is off, the path is a 404 and no factory run starts.

When the flag is on, the handler still fails closed:

- If `ARCHFACTORY_WEBHOOK_SECRET` is empty, reject the call. An empty secret must not mean "allow".
- Compare the header secret with a constant-time check. This is a local demo gate, not a vendor signature.
- Leave a `TODO(real-integration)` at that check for real provider signature verification (for example an Azure DevOps service-hook signature). Do not ship the endpoint on a reachable host until that TODO is replaced.
- Map a valid body onto the existing `WorkItem` record (`id`, `title`, `description`, `acceptanceCriteria`). If the body has only an id, load the rest from `AdoWorkItemClient`.
- Ignore any body field that tries to set a model, a provider, an approval decision, a GitLab token, or a file path. The pipeline chooses those.
- Cap sizes the way the current API does (`workItemId` at 40 characters; review markdown later capped at 100000). Reject a second delivery of the same id stored on the run, so a retry does not open a second simulated MR.

The actor recorded on the run is the configured demo user, or a dedicated `webhook` actor. `X-Archfactory-Actor` is not authentication. `DemoActorResolver` already says so, with `TODO(real-integration)` for OIDC.

#### 2.4 Metrics

`OllamaAiGateway.complete` returns only the response string. Spring AI may have usage metadata on the chat response, and Ollama may omit it. The plan adds a measured result beside the current method, without making `GenUiService`, `ReviewService`, or the manual pipeline change behavior:

- Keep `AiGateway.complete(AiCall)` as the method those three callers use.
- Add `completeMeasured(AiCall)` returning text plus provider id, model name, latency in milliseconds, and token counts.
- `AuditingAiGateway` implements both and still writes the audit row from hashes.

Token fields:

| Field | Meaning |
| --- | --- |
| `prompt_tokens`, `completion_tokens`, `total_tokens` | Provider counts when the provider sent them |
| `tokens_estimated` | `true` when any count was computed locally because the provider omitted usage |

The estimate, when needed, is `ceil(characterCount / 4)` on the prompt and on the completion, summed for the total. The UI and the benchmark table must show the estimated flag. Estimated numbers must not be labeled as measured usage. A factory run that retries the review (the existing loop of two attempts) sums latency and tokens across attempts and increments an error count for each schema failure.

These numbers are stored on domain rows so the dashboard can query them. The audit row stores a hash of a single metric line (`latencyMs`, token counts, `tokensEstimated`, overall score, schema validity, provider id, model name) plus `model_name` and status `SUCCESS` or `FAILED`. The line is not the prompt. `audit_event` still has no prompt column.

#### 2.5 Benchmark flow

New package `com.archfactory.benchmark`. It is the only new domain module. It calls `AiGateway`. It does not open its own HTTP client.

`POST /api/benchmarks` accepts a task (`FACTORY` or `ADR_REVIEW`), two or more configured model ids, and `dryRun`. `GET /api/benchmarks` and `GET /api/benchmarks/{id}` return the run and one result row per model.

- `ADR_REVIEW` scores one ADR (the sample at `GET /api/samples/adr`, or markdown supplied by the caller) through the same `ChecklistLoader` and `ReviewResponseValidator` path. A dry-run must not insert an `adr_review` row, so a benchmark does not create approval work unless the caller explicitly asks to persist a review. Default is not to persist a review.
- `FACTORY` runs the automated loop's model steps for one work item id. The dry-run returns fixture plan, stub, and ADR text and does not call Ollama. It may still open the simulated MR only when `dryRun` is false. A dry-run must not pretend a draft MR exists.
- Dry-run is the path tests use. It returns fixed scores for the five checklist ids, fixed token counts with `tokensEstimated=false` because they are fixtures, and a fixed latency. `mvn verify` must stay free of Ollama, Postgres, and API keys, matching `FactoryPipelineTest` and `FakeAiGateway`.
- A live run calls `RoutingAiGateway`. Each selected model is one result row: latency, prompt/completion/total tokens, estimated flag, overall score, per-criterion scores, schema validity, error count, and whether the call finished.

Pass rate on the dashboard is schema validity and a zero error count across the selected models, divided by the number of models. It is not an approval rate.

#### 2.6 Router

`AiConfiguration` today constructs `AuditingAiGateway` around a single `OllamaAiGateway`. The proposed bean is `AuditingAiGateway` around `RoutingAiGateway`. The router is the only implementation that chooses a provider. `OllamaAiGateway` remains the only class that touches Spring AI `ChatClient`. A future HTTP provider class also lives in `com.archfactory.ai` and uses `java.net.http.HttpClient`, not a hosted SDK, so `pom.xml` can keep the `GuardrailTest` ban on those SDK names.

Provider entries come from configuration (`ArchFactoryProperties` and environment variables), not from the request body. Each entry has an id, a kind (`ollama` or `openai-compatible`), a model name, a base URL, and `approved`. Kind `ollama` is local. Anything else is external.

An external call is sent only when both are true: `ARCHFACTORY_ALLOW_EXTERNAL_PROVIDERS=true`, and that provider's `approved` is true. Either one false means the router throws `ArchFactoryException` before it opens a socket, and appends audit action `AI_PROVIDER_BLOCKED` with status `FAILED`. The input hash covers provider id, model name, and the reason. The prompt is not written to the audit table and is not sent.

Default in `.env.example`, `application.yml`, and the Compose `app` profile: the global flag is `false`, and no external provider is approved. The demo still reaches `http://localhost:11434` or `http://ollama:11434`.

`AiCall` gains an optional model id. When it is absent, the router uses `archfactory.ai.model` (`llama3.1:8b`). Generative UI, manual factory, and manual review keep that default, so those screens do not change unless a later change adds a selector.

#### 2.7 Read-only MCP

Proposed package `com.archfactory.mcp`, loaded only when `archfactory.mcp.enabled` is `true` (`ARCHFACTORY_MCP_ENABLED`, default `false`). The transport is Streamable HTTP on the existing server, path `/mcp`, bound for local use. There is no second process and no write tool.

Tools and resources:

| Name | Behavior |
| --- | --- |
| Resource `archfactory://checklist/default-adr-checklist` | Returns `ChecklistLoader.load()`. The payload still includes the placeholder warning. |
| Tool `get_adr_checklist` | Same document, as a tool result. |
| Tool `score_adr_readonly` | Scores markdown with the checklist. Does not insert `adr_review`, `adr_embedding`, `factory_run`, or `approval_decision`. Does not call `GitLabClient` or `ApprovalService`. A model call still goes through `AiGateway`, so `audit_event` gains one append-only hash row. That append is the ADR-0003 record, not an approval. |
| Tool `list_benchmark_results` | Reads `benchmark_result` rows. Returns metrics, not prompts and not code stubs. |

Any other tool name, including approve, reject, merge, deploy, start factory, delete, and webhook replay, returns an error and calls none of those services. Initialize and `tools/list` advertise only the tools in the table.

Cursor registration, for a later README update, when the flag is on and the backend is on loopback:

```json
{
  "mcpServers": {
    "archfactory": {
      "url": "http://127.0.0.1:8080/mcp"
    }
  }
}
```

If the installed Cursor build only supports stdio servers, the same URL is wrapped by a local stdio-to-HTTP proxy. The server still refuses writes. The snippet is not added to the repo in this change, and the flag stays off, so a developer who copies it before the implementation exists will simply fail to connect.

#### 2.8 Diagram

```mermaid
flowchart TD
  subgraph entry [Entry]
    Manual["POST /api/factory/runs\nunchanged Day 2 loop"]
    Auto["POST /api/factory/runs/automated\nFactoryPage second button"]
    Hook["POST /api/factory/webhooks/work-item\nflag default false"]
  end
  Manual --> Pipe["FactoryPipeline.run\nfive current steps"]
  Hook --> Closed{Flag on and secret set?}
  Closed -->|no| Deny["404 or 401\naudit FAILED, hash only"]
  Closed -->|yes| Auto
  Auto --> Load["AdoWorkItemClient or WorkItem payload"]
  Load --> Gen["AiGateway plan, stub, ADR draft"]
  Gen --> Review["ReviewService + default-adr-checklist"]
  Review --> Metrics["factory_run metrics\nlatency, tokens, score, schema"]
  Metrics --> Audit["audit_event append\nSHA-256 only"]
  Audit --> MR["GitLabClient.openDraft\nSIMULATED, never merged"]
  MR --> Wait["PENDING_APPROVAL"]
  Wait --> Human["POST /api/approvals/FACTORY_RUN/id\nand a separate REVIEW decision"]

  Bench["POST /api/benchmarks\ndry-run or selected models"] --> Router["RoutingAiGateway\nsole model selector"]
  Router --> Ollama["OllamaAiGateway\nChatClient, local"]
  Router --> Block["External call blocked\nunless both approval flags"]
  Bench --> Rows["benchmark_run and benchmark_result"]
  Rows --> UI["Benchmark page\ntable, bars, KPI cards"]
  Rows --> GenUi["SpecRenderer allow-list\nkpiCard, table, barChart"]
  MCP["GET/POST /mcp\nflag default false"] --> ReadOnly["checklist, score without insert,\nbenchmark metrics"]
  ReadOnly --> Review
  ReadOnly --> Rows
```

### 3. Impact on existing components

No file in this section changes in the documentation pull request. The notes are the impact of a later implementation.

#### 3.1 AI gateway (`com.archfactory.ai`)

Current types: `AiGateway` (one method, `complete`), `AiCall`, `OllamaAiGateway`, `AuditingAiGateway`. `AiConfiguration` builds the chain. `OllamaAiGateway` is documented as the only class that invokes the model. Callers are `FactoryPipeline` (three calls), `ReviewService` (score and one retry), and `GenUiService` (spec and retries). Tests use `FakeAiGateway` and `InMemoryAuditSink`.

Later impact:

- `AiCall` may carry an optional model id. Null means today's `ArchFactoryProperties.Ai.model`.
- `completeMeasured` is additive. `complete` stays, and `FakeAiGateway` keeps working for current tests. A measured fake is added for metric tests.
- `RoutingAiGateway` becomes the delegate inside `AuditingAiGateway`. `OllamaAiGateway` stays the local ChatClient class. `GuardrailTest` must be updated in the same change that adds an HTTP provider class: `ChatClient` remains only in `OllamaAiGateway` and `AiConfiguration`; the HTTP class lives under `ai/`; Java sources still must not contain `api.openai.com`, `anthropic`, or `generativelanguage`; `pom.xml` still must not contain the hosted SDK artifact names. Base URLs are configuration, not literals in code.
- External refusal happens in the router, before the HTTP class is invoked, and is audited as `AI_PROVIDER_BLOCKED`.
- `AuditingAiGateway` must keep logging only the exception class name. `OllamaAiGateway` already avoids logging the prompt because the exception text can echo it. The HTTP class has to follow that rule.
- ADR-0002 is still the accepted decision. Implementing the HTTP class does not enable it. Enabling it requires a new ADR that records the exception, the flag default, and the data that would leave the machine. Until that ADR is accepted, the flag stays false.

`GenUiService` and the manual review path keep calling `complete` on the default local model. They do not need a provider argument to keep today's behavior.

#### 3.2 Angular UI and Generative UI (`frontend/`)

Current routes in `frontend/src/app/app.routes.ts`: `/` (`HomePage`), `/review`, `/genui`, `/factory`, `/audit`. Navigation is `frontend/src/app/app.html`. HTTP is `ApiService` in `frontend/src/app/api.service.ts`. The factory screen is `frontend/src/app/pages/factory.page.ts`: work-item select, "Start factory run", step list, plan, stub, ADR draft, "Send ADR draft to review", simulated MR URL, and `ApprovalBar` with type `FACTORY_RUN`. Generative UI (`genui.page.ts`, `spec-renderer.ts`, `widgets.ts`) renders only `kpiCard`, `table`, `barChart`, `pieChart`, `filter`, `form`, and `textBlock`. `UiSpecValidator` and `UnsafeText` reject HTML, scripts, URLs, and forbidden keys such as `href` and `innerHTML`. The only frontend unit test today is `app.spec.ts`, which checks that the brand name renders. `npm run build` is the check named in the README.

Later impact:

- `ApiService` gains `startAutomatedRun`, benchmark list/create, and metric fields on `FactoryRun`. The existing `startRun` method stays pointed at `POST /api/factory/runs`.
- `FactoryPage` keeps the current button and step list. A second button calls the automated endpoint and polls the same `GET /api/factory/runs/{id}` until status is not `RUNNING`. The step list grows when the server sends `REVIEW_ADR` and `RECORD_METRICS`. The page shows overall score, the five item scores, latency, token counts, the estimated flag, provider/model, schema pass or fail, the linked review, and the MR URL. `ApprovalBar` stays. Approving still posts to `/api/approvals/FACTORY_RUN/{id}` and does not hide the separate review decision.
- New `frontend/src/app/pages/benchmark.page.ts` on route `/benchmark`, linked from `app.html`. The page loads `GET /api/benchmarks`, shows a comparison table, and renders latency, tokens, ADR score, and pass rate with the existing `BarChartWidget` and `KpiCardWidget` patterns (or the same SVG approach those widgets use). A button posts `POST /api/benchmarks` with `dryRun: true` by default in the UI so a click works without a live model. A second control can select configured local models when the backend reports them.
- Generative UI integration does not send benchmark rows through the model by default. The benchmark page builds a `UiSpec` in the browser: one `kpiCard` per headline number, one `table` of models, one `barChart` for latency and one for ADR score. Labels and values are plain text, so they pass `UnsafeText`. The spec is handed to the existing `SpecRenderer`. It is not stored and not approved unless the person uses the current Generate flow, which still returns `PENDING_APPROVAL`. An optional "ask the model to narrate" button can call `POST /api/genui/specs` later. That call stays on the local gateway, and the spec stays pending. It is not required for the dashboard.
- `HomePage` can gain a sentence that the automated run and the benchmark exist. The Day 1, Day 2, and Day 3 cards stay, so the current script still has a home.
- `app.spec.ts` should gain a test that the Factory template contains the automated action and that a benchmark comparison spec uses only allow-listed component types. `npm run build` and `npm test` remain the frontend gates.

The allow-list does not grow for this work. A benchmark chart that needs a new component type is a separate decision, because `UnsafeText` and the JSON schema are the injection boundary for Generative UI.

#### 3.3 PostgreSQL and pgvector

`backend/src/main/resources/db/migration/V1__init.sql` is the only migration. Tables: `adr_review`, `adr_embedding`, `ui_spec`, `factory_run`, `approval_decision`, `audit_event`. `GuardrailTest.migrationIsAppendOnlyAndEnablesPgvector` reads `V1__init.sql` for `vector`, the three audit triggers, and the word `append-only`. Hibernate `ddl-auto` is `validate`.

Do not edit `V1__init.sql`. Add `V2__factory_metrics_and_benchmark.sql`.

Proposed columns on `factory_run`, all nullable so existing rows still validate:

- `automated` boolean
- `provider_id` varchar
- `latency_ms` bigint
- `prompt_tokens`, `completion_tokens`, `total_tokens` integer
- `tokens_estimated` boolean
- `adr_score` double precision
- `schema_valid` boolean
- `error_count` integer
- `webhook_delivery_id` varchar, unique when not null

`status` stays inside the existing check (`RUNNING`, `PENDING_APPROVAL`, `APPROVED`, `REJECTED`, `FAILED`). `linked_review_id` already references `adr_review`.

New tables:

- `benchmark_run`: id, task type (`FACTORY` or `ADR_REVIEW`), `dry_run`, status, `created_by`, `created_at`. No prompt column and no ADR markdown column. Store a SHA-256 of the task input if a later audit needs to correlate, using the same hex length as `audit_event.input_sha256` (64).
- `benchmark_result`: id, `benchmark_run_id`, `provider_id`, `model_name`, `local` boolean, latency and token columns matching the factory metrics, `tokens_estimated`, `overall_score`, `criterion_scores_json` (the five checklist ids only), `schema_valid`, `error_count`, `finished` boolean, `created_at`.

`adr_embedding` is unchanged. Benchmarks do not write vectors. The `TODO(real-integration)` on that column stays a local-embedding task. pgvector remains installed and unused, which is the current MVP behavior.

`criterion_scores_json` holds scores and short comments that `ReviewResponseValidator` already accepted. It does not hold the source ADR. The source ADR for a real review remains `adr_review.adr_markdown`, because a person has to read it. A dry-run benchmark does not copy that text into `benchmark_result`.

#### 3.4 Append-only `audit_event`

The table columns are id, `timestamp`, actor, `action_type`, module, `target_id`, `model_name`, `input_sha256`, `output_sha256`, and status. Status is only `SUCCESS` or `FAILED`. `AuditEvent` is `@Immutable`. `AuditEventStore` has `persist` and read queries, no update or delete. `AuditRecorder.toRecord` hashes with `Sha256Hex.ofNullable`. Triggers `audit_event_no_update`, `audit_event_no_delete`, and `audit_event_no_truncate` call `archfactory_reject_audit_mutation`. Grants are revoked as well. The trigger is the control that works for the demo superuser, as ADR-0003 says.

Later impact:

- Do not add a prompt, response, or code column. Do not drop or replace the triggers. V2 must not mention `UPDATE` or `DELETE` against `audit_event`.
- New action types are strings in the existing `action_type` varchar(100). Proposed names: `FACTORY_AUTOMATED_COMPLETE`, `FACTORY_AUTOMATED_FAILED`, `FACTORY_WEBHOOK_REJECTED`, `AI_PROVIDER_BLOCKED`, `BENCHMARK_RECORDED`, `MCP_SCORE_READONLY`. Module names fit the existing varchar(100): `factory`, `ai`, `benchmark`, `mcp`.
- Metric numbers live on `factory_run` and `benchmark_result`. The audit output hash is a proof of the metric line, not the chart's data source. A wrong number is corrected by a new audit row, never by updating the old one.
- `AuditingAiGateway` remains the writer for model calls. Feature code appends its own `AuditCommand` for the pipeline, the blocked provider, and the webhook rejection, the same way `FactoryService` already appends `FACTORY_RUN_READY` and `FACTORY_RUN_FAILED`.
- MCP `score_adr_readonly` may append one audit row when it calls the model. It must not update an older row. If the team later decides that MCP must not write at all, drop that tool and keep `get_adr_checklist` and `list_benchmark_results`, which are reads. Section 5 records that choice as open.
- `GET /api/audit` stays the viewer. The audit page does not need a new API to show the new action types.

#### 3.5 Human approval gate

`POST /api/approvals/{type}/{id}` in `ApprovalController` is the only finalize path. `ApprovalService` loads `AdrReview`, `UiSpecEntity`, or `FactoryRun`, requires `PENDING_APPROVAL`, writes `approval_decision`, and appends `APPROVAL_DECISION` with the reviewer name as the actor. The note returned for a factory run already says the decision does not merge and does not deploy. `ensurePending` rejects a second decision.

Later impact:

- The automated executor must call the same `FactoryRun.complete` path, which sets `PENDING_APPROVAL`, and must not call `decide`.
- No new `ApprovalTargetType` is required for metrics, benchmarks, or MCP. Benchmarks are measurements, not artifacts awaiting approval. If a later product wants a person to approve a benchmark before it is shown, that is a new target type and a new ADR, not part of this plan.
- The linked review remains a second gate. The Factory screen should not send `APPROVE` for `REVIEW` just because the run was approved.
- Webhook delivery must not include a decision field that `ApprovalService` would honor.
- MCP must not call `ApprovalService`. A test should fail if a tool named `approve` reaches `decide`.

### 4. Phased rollout

Each phase is a later change. This document is phase 0. Feature flags default to off in `application.yml`, `.env.example`, and the Compose `app` service. Tests construct flags in memory. They do not read a developer `.env`.

#### Phase 0 — this document

Ships the plan only. No Java, TypeScript, SQL, `pom.xml`, `package.json`, or Compose change.

Verification: the diff has no application code. `docs/architecture/overview.md` is the previous architecture note moved, with the two README links updated, because `docs/architecture.md` cannot remain a file beside a `docs/architecture/` directory.

#### Phase 1 — automated local pipeline

Ships:

- `POST /api/factory/runs/automated` and the Factory screen button.
- Automated steps in section 2.2, including review, metrics, simulated draft MR, and stop at `PENDING_APPROVAL`.
- V2 nullable metric columns and the `FactoryRun` fields that map to them.
- Audit actions for the automated result.
- The manual `POST /api/factory/runs` and `submit-review` button unchanged.

Stays behind flags, and the routes are absent while the flags are off:

- `ARCHFACTORY_WEBHOOKS_ENABLED=false`
- `ARCHFACTORY_ALLOW_EXTERNAL_PROVIDERS=false`
- `ARCHFACTORY_MCP_ENABLED=false`

Verification gate:

- `cd backend && mvn verify` with `FakeAiGateway`. Assert the automated step names and order, `PENDING_APPROVAL`, a linked review id, metric fields, a `SIMULATED-` URL, `merged=false`, audit hashes of length 64, and no prompt text in the audit records.
- An unknown work item still fails in `FETCH_WORK_ITEM` and does not call the model, as `FactoryPipelineTest` already requires for the manual path.
- `ApprovalServiceTest` still shows that only the approval API finalizes a run, and that finalizing does not call GitLab.
- `cd frontend && npm run build` and `npm test`.
- Manual script check: Day 2 "Start factory run" still stops before review. The new button continues through review and still shows the approval bar.

#### Phase 2 — local router and benchmark dashboard

Ships:

- `RoutingAiGateway` with one or more local Ollama models from configuration. The default model remains `llama3.1:8b`.
- External provider entries may be parsed, and every external call hits `AI_PROVIDER_BLOCKED` while the global flag is false.
- `com.archfactory.benchmark`, V2 or V3 tables if phase 1 already used V2, and the three benchmark endpoints.
- Dry-run fixtures so CI does not need a model.
- `/benchmark` and the Generative UI rendering path in section 3.2.
- `GuardrailTest` updated in this same change, to the rules in section 3.1. The test is not weakened in an earlier pull request.

Stays off:

- The external global flag and every provider `approved` flag.
- Webhooks.
- MCP.
- Compose does not set the external flag to true.

Verification gate:

- A unit test selects an external provider id, expects the error, expects no interaction with the HTTP client, and expects one `AI_PROVIDER_BLOCKED` audit row whose record does not contain the prompt.
- A dry-run benchmark with two model ids persists two `benchmark_result` rows with latency, tokens, five criterion scores, schema validity, and error count.
- A live test is not required in `mvn verify`. A manual note can say how to point two local tags at Ollama.
- Frontend: the comparison view renders with fixture rows, and the generated `UiSpec` uses only the allow-listed types.
- Existing `ReviewServiceTest`, `GenUiServiceTest`, and `FactoryPipelineTest` still pass against `complete`, not against a network.

#### Phase 3 — external providers remain a closed gate

This phase does not turn the flag on. It is the decision gate in front of any sandbox use.

Ships only if the team accepts a new ADR (proposed number 0004) that supersedes the "no external path" consequence of ADR-0002 for a named provider, a named base URL, and a named data class (synthetic demo text versus anything that could be customer or payment data). The ADR must say the flag default stays false in the repository.

Until that ADR is accepted, phase 2's blocked client is the end of the external story. `.env.example` may document the variable with the value `false` and a comment that `true` is forbidden without the ADR. No token is committed.

Verification gate if the ADR is accepted and a sandbox is configured outside this repository's defaults:

- Repeat the phase 2 block test with the flag false.
- A separate test with both flags true uses a stub HTTP server, not a real provider, and asserts the request host equals the configured base URL.
- Audit still has hashes only.
- The factory run started through that provider still ends at `PENDING_APPROVAL` and still uses `SimulatedGitLabClient` unless GitLab mode was changed. `RestGitLabClient` remains the non-calling stub with `TODO(real-integration)`.

#### Phase 4 — read-only MCP

Ships `com.archfactory.mcp` under the flag, the tools in section 2.7, and the `.cursor/mcp.json` snippet in the README in both languages.

Stays off in Compose and in `.env.example`.

Verification gate:

- Flag false: `/mcp` is 404, and the application context does not load the MCP controller.
- Flag true: `tools/list` returns only `get_adr_checklist`, `score_adr_readonly`, and `list_benchmark_results`.
- A tools call for `approve`, `merge`, `openDraft`, or `start` returns an error. `ApprovalService` and `GitLabClient` receive no call.
- `score_adr_readonly` does not call `AdrReviewRepository.save`. If it calls the model, there is one new audit row and no new `adr_review` row.
- `list_benchmark_results` returns metrics and does not return `adr_markdown` or `code_stub`.
- `mvn verify`, `npm run build`, and `npm test` stay green. Frontend does not need an MCP screen.

### 5. Open questions and risks

**ADR-0002 versus a multi-model router.** The accepted ADR says all generation goes through `OllamaAiGateway` and that a hosted model was rejected so the demo could not be pointed at one by changing a URL. A configurable base URL is exactly that rejected path. The mitigation is the double flag, the default false, the audit on the blocked call, and a new ADR before anyone sets the flag. Until that ADR exists, "OpenAI-compatible" in this plan is a closed design, not an enabled integration. Open question: does the team want the HTTP class in the repository at all while the flag is false, or only the router and the block test with a fake external kind? Recommendation: include the class only when the block test can prove it is not called. Do not add a provider SDK.

**Local Ollama stays the default.** `OLLAMA_BASE_URL` and `ARCHFACTORY_AI_MODEL` stay the demo path. Extra local models are additional Ollama tags on the same host, pulled the way `ollama-pull` already pulls one model. They are not external. Open question: which second local tag is worth the disk space in the demo. The plan does not pick one. Dry-run covers CI either way.

**Webhook authentication.** A shared header secret is a placeholder. The `TODO(real-integration)` has to name the real scheme before the flag is turned on in any shared environment. Risks if that is skipped: anyone who can reach port 8080 can start runs, fill `factory_run` with attacker-controlled text, and spend local model time. Fail closed on an empty secret. Do not register the route when the flag is false. Open question: whether inbound webhooks belong in this demo at all. The Factory button delivers the same loop without a new public route. Recommendation: implement the button in phase 1, and leave the webhook unimplemented until signature verification is specified. The route name in this plan is the contract if it is built later.

**Prompt injection.** Work item descriptions and webhook bodies are concatenated into prompts by `WorkItem.forPrompt` and `FactoryPrompts`. `UnsafeText` protects Generative UI JSON and review JSON. It does not sanitize the prompt. A malicious description can try to override the checklist or ask the model to emit a merge instruction. Mitigations that stay compatible with the current code: the checklist file and the system prompts stay on the server; the model does not choose the next tool; review output must still parse as the checklist JSON; the code stub is stored, not compiled or executed; the MR body stays the fixed string the pipeline already uses ("ArchFactory simulated draft. Do not merge."); the webhook cannot set the branch to an arbitrary path beyond the id already used in `archfactory/{id}-…`. Open question: whether to run `UnsafeText.problem` on webhook description fields and reject URLs there. Sample work items should be checked before that rule is turned on, so the mock data does not start failing.

**No auto-merge and no deploy.** `GitLabClient` has no merge method. `RestGitLabClient` throws and does not call out. The pipeline already refuses a result that is merged or not a draft. Approval of a factory run must remain a status change on `factory_run` only. Open question: none on the mechanism. The risk is a future change that "helpfully" calls GitLab from `ApprovalService`. The phase 1 test should keep asserting that the approval service has no GitLab dependency.

**PII and code leakage.** `factory_run` stores the plan, the stub, and the ADR draft in full. `adr_review` stores `adr_markdown` in full. That is intentional, so a person can read them, and ADR-0003 says those tables are not the audit log. The new risk is copying that text into more places. Benchmark rows must not. MCP list results must not. Audit rows must not. Review comments returned by `score_adr_readonly` can still paraphrase the ADR. Open question: should that tool return scores only, with comments omitted, to reduce what lands in a Cursor transcript? Recommendation: return item id, score, and a short comment, and do not echo the submitted markdown back. The caller already has the markdown.

**Token estimates.** A benchmark that mixes measured Ollama counts and `chars/4` estimates will mislead a fintech comparison. The estimated flag is mandatory. Open question: whether the dashboard hides estimated totals from the bar chart and shows them only in the table. Recommendation: chart measured values, and show estimated values in the table with the flag visible.

**Two human gates.** The automated loop creates a pending factory run and a pending review. That matches today's split and avoids a single click approving a weak security score. Open question: the demo script may want one click. Recommendation: keep two gates. The UI can place them on one screen so the demo does not feel like two products.

**MCP audit append versus "read-only".** Appending `audit_event` is a write. It is also the control ADR-0003 requires for a model call. Open question for the security review: is that append acceptable on a tool named read-only? Recommendation: yes, one append, no domain insert. If the answer is no, ship MCP without `score_adr_readonly`. Scoring stays on `POST /api/reviews`, which already persists a pending review on purpose.

**Actor header.** `X-Archfactory-Actor` and `ARCHFACTORY_DEMO_USER` are display names. They must not authorize approval, webhook intake, external-provider override, or MCP. OIDC remains `TODO(real-integration)` on `DemoActorResolver`.

**Non-determinism.** `llama3.1:8b` is not deterministic, and the README already says to fall back to the sample ADR when a generated draft looks accidentally strong. Benchmarks of live models will move between runs. They are not a release gate. Dry-run is the gate inside `mvn verify`.

**Placeholder checklist.** Scores are demo scores. `default-adr-checklist.json` says `TEMPORARY PLACEHOLDER`. The benchmark must show the checklist id and version (`0.1.0-placeholder`) so a comparison is not mistaken for the official Architecture & R&D checklist.

**Schema migration risk.** `ddl-auto: validate` will refuse to boot if the entity and V2 diverge. Phase 1 and phase 2 should land the migration and the entity in the same change. Tests that do not boot Flyway, which is the current unit-test style, will not catch that. A later CI job that boots Postgres would. It is not required to design the feature, and this plan does not add it in phase 0.

**Port exposure.** Compose publishes Postgres `5432`, Ollama `11434`, backend `8080`, and frontend `8088` when the `app` profile is on. New routes inherit that. Defaults off are what keep webhooks and MCP from becoming part of `docker compose --profile app up --build`.

---

## العربية

### مراجعة: خمس قدرات

الترتيب المعتمد صار خمس قدرات لا ثلاثًا. تُبنى وتُشرح بهذا الترتيب:

1. **خط مصنع البرمجيات الآلي** على النموذج المحلي، مع ويب هوك خلف علم.
2. **موجّه النماذج ولوحة المقارنة بأسلوب ADEMark**، والمزود الخارجي ممنوع ما لم يُضأ علما الموافقة معًا.
3. **ArchFactory كموضوع مقارنة.** كل سجل قرار ينتجه المصنع يُكتب في `benchmark_result` بالموضوع `ArchFactory` إلى جانب النماذج الأخرى، فتصبح اللوحة تاريخًا لدرجات الحوكمة.
4. **موجّه تكيفي بحلقة مغلقة.** وضع `auto` يقرأ هذه الدرجات ونسبة سلامة المخطط ويختار أفضل نموذج معتمد حاليًا. بلا تاريخ يرجع إلى Ollama المحلي. الاختيار وأساس الدرجة يُبصمان في `audit_event` ويظهران في `GET /api/ai/routing`.
5. **MCP للقراءة فقط في Cursor**، مطفأ ما لم يكن `ARCHFACTORY_MCP_ENABLED=true`.

التسجيل الذاتي يأتي بعد وجود اللوحة لأنه يكتب الجداول نفسها. الموجّه التكيفي يأتي بعد وجود الدرجات لأنه يقرأها فقط. MCP أخيرًا لأنه يكشف نص القائمة والدرجات واتجاه ArchFactory والتوصية، ويجب ألا يكون واجهة كتابة.

```mermaid
flowchart TD
  Auto["POST /api/factory/runs/automated"] --> Loop["تحميل ومسودة ومراجعة ومقاييس وطلب دمج محاكى"]
  Hook["POST /api/factory/webhooks/work-item\nالعلم مطفأ"] --> Loop
  Loop --> Pending["PENDING_APPROVAL"]
  Loop --> Self["benchmark_result بالموضوع ArchFactory"]
  Bench["POST /api/benchmarks"] --> Rows["benchmark_result لكل نموذج"]
  Self --> Rows
  Rows --> Board["شاشة Benchmark وقائمة الواجهة التوليدية"]
  Rows --> AutoRoute["وضع التوجيه auto"]
  AutoRoute --> Local["Ollama المحلي إذا لم يوجد تاريخ"]
  AutoRoute --> Block["الخارجي ممنوع ما لم يُضأ العلمان"]
  MCP["POST /mcp العلم مطفأ"] --> Read["القائمة ودرجة بلا حفظ والاتجاه والتوجيه"]
```

أثر المخطط في `V2__factory_metrics_and_benchmark.sql` فقط: أعمدة مقاييس تقبل الفراغ على `factory_run`، ثم `benchmark_run` و`benchmark_result`. جدول `audit_event` لا يُحدَّث. `adr_embedding` يبقى فارغًا. ملف V1 لا يُمس.

الأعلام التي تبقى مطفأة في `.env.example` وCompose: `ARCHFACTORY_ALLOW_EXTERNAL_PROVIDERS` و`ARCHFACTORY_WEBHOOKS_ENABLED` و`ARCHFACTORY_MCP_ENABLED`. وضع `ARCHFACTORY_AI_ROUTING_MODE` يبقى `default`.

خطر إضافي: الموجّه التكيفي قد يغيّر أي نموذج محلي يكتب السجل التالي من غير أن يختار إنسان النموذج. هو لا يستطيع الاعتماد ولا الدمج ولا نداء مزود خارجي غير معتمد. حلقة تغذية ضعيفة تظهر على شاشة Benchmark وفي نص التفسير. الرموز المقدَّرة تبقى معلَّمة. توقيع HMAC للويب هوك ما زال `TODO(real-integration)`.

### 1. ترتيب الأولوية ومسوّغاته

تُبنى الإضافات الثلاث بهذا الترتيب:

1. **خط مصنع البرمجيات الآلي**، على النموذج المحلي الذي يستخدمه العرض اليوم.
2. **موجّه النماذج المتعددة ولوحة مقارنة على طريقة ADEMark**، مع رفض أي مزود خارجي ما لم يُفتح علم موافقة صريح.
3. **نقطة MCP اختيارية للقراءة فقط في Cursor**، وتبقى مغلقة ما لم يُضبط `ARCHFACTORY_MCP_ENABLED`.

هذا الترتيب هو الذي يُعرض أولًا على شاشة المصنع الحالية، وهو الذي يضيف أقل حدود ثقة جديدة قبل إغلاق الحدود القديمة.

**لماذا يأتي الخط الآلي أولًا.** نص الدقائق العشر وخطة الأيام الثلاثة يرويان القصة نفسها على دفعتين يدويتين. اليوم الثاني يستدعي `POST /api/factory/runs` لعنصر `WI-1042` ويراقب `FactoryPipeline` وهو ينفّذ `FETCH_WORK_ITEM` ثم `GENERATE_PLAN` ثم `GENERATE_CODE` ثم `GENERATE_ADR` ثم `OPEN_DRAFT_MR`. اليوم الثالث نقرة مستقلة، `POST /api/factory/runs/{id}/submit-review`، تستدعي `ReviewService.create` وتخزّن صف `adr_review` بحالة `PENDING_APPROVAL`. جمع النداءين هو حلقة ADEMark التي يراها الجمهور: زر واحد، تظهر درجات قائمة المراجعة، ويظهر عنوان طلب الدمج المحاكى، ويتوقف التشغيل على شريط الموافقة الذي ترسمه `FactoryPage` أصلًا. المسار يبقى داخل حزم موجودة اليوم (`factory` و`review` و`ai` و`audit` و`approval` و`integration.ado` و`integration.gitlab`). النموذج ما زال `llama3.1:8b` المحلي عبر `ARCHFACTORY_AI_MODEL`. نقطة الويب هوك التي قد تقبل جسمًا غير موثوق تبقى مغلقة. لا شيء في هذه المرحلة يخالف ADR-0002.

**لماذا يأتي الموجّه ولوحة المقارنة ثانيًا.** المقارنة لا معنى لها قبل أن تستقر المهمة. المهمة هي حلقة المصنع مع قائمة `backend/src/main/resources/checklists/default-adr-checklist.json` (البنود `context` و`alternatives` و`tradeoffs` و`security` و`nfrs`، والدرجة من 0 إلى 5). بناء المقارنة أولًا يعني اختراع مسار درجات ثانٍ، أو تجميد المقارنة على واجهة المراجعة اليدوية ثم إعادتها حين يتغير الخط. الموجّه هو أيضًا أول تصميم يستطيع مغادرة الجهاز. ADR-0002 يمنع النموذج المستضاف في هذا العرض، واختبار `GuardrailTest.onlyTheOllamaGatewayTalksToAModel` يرفض عميل نموذج ثانٍ، وملف `pom.xml` يجب ألا يكتسب حزمة مزود مستضاف. تقديم الموجّه قبل الخط يصرف ميزانية المخاطرة على شاشة لا يحتاجها نص العرض الحالي. تقديمه ثانيًا يسمح للوحة أن تقارن نماذج Ollama المحلية، مع تشغيل جاف حتمي، بينما يبقى `ARCHFACTORY_ALLOW_EXTERNAL_PROVIDERS` بالقيمة `false`.

**لماذا تأتي نقطة MCP أخيرًا.** Cursor أداة للمطور، وليست عرض المهندس المعماري. الصفحة الرئيسية و`FactoryPage` و`ReviewPage` و`GenUiPage` لا تحتاجها. خادم MCP مستمع جديد على عملية Spring Boot نفسها التي ينشرها `docker-compose.yml` على المنفذ 8080 في ملف التعريف `app`. البيانات التي قد يعيدها تشمل نص القائمة وتعليقات المراجعة، و`adr_review.adr_markdown` و`factory_run.code_stub` نص كامل عن قصد (ADR-0003). كشف ذلك قبل وجود جداول المقارنة يعني أن سطح الأداة سيتغير مرة أخرى. نقطة قراءة فقط ومغلقة افتراضيًا ما زالت تحتاج مراجعة أمنية، وتنتظر حتى تستقر القراءات.

**ما يرفضه هذا الترتيب.** لا يفتح مزودات خارجية لكي يشبه العرض الأول ADEMark. لا يعتمد آليًا، ولا يدمج آليًا، ولا ينشر، لكي «تكتمل» الحلقة. `GitLabClient` بلا عملية دمج. `FactoryRun.complete` يضع `PENDING_APPROVAL`. `ApprovalService` هو الكاتب الوحيد لحالتَي `APPROVED` و`REJECTED`. هذه الحقائق تبقى في كل مرحلة.

### 2. تدفق البيانات من طرف إلى طرف

#### 2.1 ما هو موجود اليوم

`POST /api/factory/runs` بجسم `{ "workItemId": "WI-1042" }` يعالجه `FactoryController.start`. `FactoryService.start` يحمّل عنصر العمل عبر `AdoWorkItemClient` (الافتراضي `mock` هو `MockAdoWorkItemClient` ويقرأ `sample-data/ado/work-items.json`)، يدرج صف `factory_run` بحالة `RUNNING`، ويسلّم المعرّف إلى منفّذ `factoryExecutor` المعرّف في `FactoryConfiguration`. ثم `FactoryPipeline.run`:

1. يحمّل عنصر العمل مرة أخرى ويضيف تدقيقًا بالإجراء `FACTORY_FETCH_WORK_ITEM`.
2. يستدعي `AiGateway.complete` لإجراءات `FACTORY_PLAN` و`FACTORY_CODE` و`FACTORY_ADR`. `AuditingAiGateway` يغلّف المفوَّض ويطلب من `AuditSink` تخزين بصمات SHA-256، لا نص الطلب.
3. يفتح مسودة عبر `GitLabClient.openDraft`. الافتراضي `SimulatedGitLabClient` يعيد عنوانًا على `gitlab.example.invalid` يحتوي `SIMULATED-`، مع `draft=true` و`merged=false`. الخط يرمي استثناءً إذا فشل هذا الفحص.
4. يعيد `DecisionStatus.PENDING_APPROVAL`. `FactoryService` ينسخ الخطة وهيكل الكود ومسودة السجل وحقول طلب الدمج إلى الصف، ويضيف `FACTORY_RUN_READY`.

المراجعة ليست جزءًا من هذه الدالة. `POST /api/factory/runs/{id}/submit-review` طلب ثانٍ. الحساب يستخدم `ChecklistLoader` (القائمة `default-adr-checklist` بالإصدار `0.1.0-placeholder`) و`ReviewPrompts` و`ReviewResponseValidator`. الدرجة الصالحة تُخزَّن عبر `AdrReview.pending`. عمود `adr_embedding.embedding` يبقى فارغًا. نوع المتجه `vector(768)` وعليه `TODO(real-integration)`.

لا يوجد ويب هوك، ولا جدول مقارنة، ولا موجّه نماذج، ولا نقطة MCP.

#### 2.2 الحلقة الآلية المقترحة

يبقى `POST /api/factory/runs` و`FactoryPipeline.run` كما هما، حتى يحتفظ `FactoryPipelineTest` ونص اليوم الثاني بالخطوات الخمس الحالية. تُضاف نقطة دخول ثانية: `POST /api/factory/runs/automated` بالجسم نفسه (`workItemId` بحد 40 حرفًا). تكتسب `FactoryPage` زرًا ثانيًا بجانب «Start factory run». الزر الحالي يبقى.

تعمل الدالة الآلية داخل `factoryExecutor` وتتوقف من نفسها. لا تستدعي `ApprovalService`. أسماء الخطوات المقترحة بالترتيب:

| الخطوة | تعتمد على | ما يُكتب على التشغيل |
| --- | --- | --- |
| `FETCH_WORK_ITEM` | `AdoWorkItemClient.getWorkItem` | العنوان يُنسخ إلى `factory_run` كما اليوم |
| `GENERATE_PLAN` | `AiGateway`، الإجراء `FACTORY_PLAN` | `plan_markdown` يبقى حتى تعرض شاشة المصنع الخطة |
| `GENERATE_CODE` | `AiGateway`، الإجراء `FACTORY_CODE` | `code_stub` ما زال مسبوقًا بـ `FactoryPipeline.CODE_HEADER` |
| `GENERATE_ADR` | `AiGateway`، الإجراء `FACTORY_ADR` | `adr_draft` ما زال مسبوقًا بـ `FactoryPipeline.ADR_BANNER` |
| `REVIEW_ADR` | `ReviewService.create` | يُضبط `linked_review_id`، وصف المراجعة نفسه بحالة `PENDING_APPROVAL` |
| `RECORD_METRICS` | الساعة واستخدام البوابة | أعمدة رقمية على `factory_run` (القسم 3.3)، وبصمة تدقيق لسطر المقاييس |
| `OPEN_DRAFT_MR` | `GitLabClient.openDraft` | `mr_url` و`mr_label` و`branch_name`، وما زال طلبًا غير مدمج |

ثم يبقى التشغيل على `PENDING_APPROVAL` ومعه الهيكل، ومسودة السجل، والمراجعة المرتبطة (الدرجات والتعليقات)، والمقاييس، ورابط طلب الدمج المحاكى. `GET /api/factory/runs/{id}` ما زال طريقة استطلاع الصفحة. `DecisionStatus` لا يكتسب قيمة جديدة. `RUNNING` تعني أن المنفّذ يعمل. `FAILED` تعني أن خطوة رمت استثناءً. `PENDING_APPROVAL` تعني أن الآلة توقفت وعلى الإنسان استخدام `POST /api/approvals/FACTORY_RUN/{id}`.

اعتماد تشغيل المصنع يجب ألا يعتمد المراجعة المرتبطة. `ApprovalTargetType` هو `REVIEW` أو `GENUI_SPEC` أو `FACTORY_RUN`، و`ApprovalService.decideRun` يغيّر ذلك التشغيل فقط. المراجعة المرتبطة تبقى على بوابتها: `POST /api/approvals/REVIEW/{id}`. الواجهة تعرض الاثنين، والرابط إلى `/review?id=` الذي تعرف صفحة المصنع رسمه اليوم.

النجاح والفشل في هذه الحلقة ليسا عتبة درجات مخفية. القائمة بلا عتبة نجاح اليوم، والدرجة المنخفضة في بند `security` مقصودة في عرض `sample-adrs/ADR-0001-payment-status-caching.md`، وليست سببًا ليرفض الخط نفسه. المعنى المقترح:

- **حالة الخط.** `PENDING_APPROVAL` إذا اكتملت كل خطوة. `FAILED` إذا غاب عنصر العمل، أو تعذر النموذج، أو بقي JSON المراجعة غير صالح بعد المحاولتين الحاليتين، أو لم يكن طلب الدمج مسودة غير مدمجة.
- **سلامة المخطط.** المراجعة اجتازت `ReviewResponseValidator`. هذا البت مقياس، وليس `APPROVED`.
- **درجة الحوكمة.** `adr_review.overall_score` ودرجات البنود الخمسة. استشارية. الإنسان يقرر.

#### 2.3 محفّز الويب هوك

المسار المقترح: `POST /api/factory/webhooks/work-item`.

لا يُسجَّل المسار إلا إذا كان `ARCHFACTORY_WEBHOOKS_ENABLED=true`. الافتراضي `false`، بما في ذلك خدمة `app` في `docker-compose.yml`. حين يكون العلم مطفأً، المسار 404 ولا يبدأ تشغيل مصنع.

حين يكون العلم مضاءً، المعالج يفشل مغلقًا:

- إذا كان `ARCHFACTORY_WEBHOOK_SECRET` فارغًا، يُرفض النداء. السر الفارغ لا يعني «اسمح».
- تُقارن ترويسة السر بمقارنة ثابتة الزمن. هذه بوابة عرض محلي، لا توقيع مزود.
- يبقى `TODO(real-integration)` عند هذا الفحص للتحقق الحقيقي من توقيع المزود (مثل توقيع خطاف خدمة Azure DevOps). لا يُنشر المسار على مضيف يمكن الوصول إليه قبل استبدال هذا التعليق.
- الجسم الصالح يُطابق سجل `WorkItem` الحالي (`id` و`title` و`description` و`acceptanceCriteria`). إذا حمل الجسم معرّفًا فقط، يُحمَّل الباقي من `AdoWorkItemClient`.
- يُتجاهل أي حقل يحاول ضبط نموذج أو مزود أو قرار اعتماد أو رمز GitLab أو مسار ملف. الخط هو الذي يختار ذلك.
- الحدود هي حدود الواجهة الحالية (`workItemId` أربعون حرفًا، ونص المراجعة لاحقًا بحد 100000). تسليم ثانٍ للمعرّف نفسه المخزَّن على التشغيل يُرفض، حتى لا تفتح إعادة المحاولة طلب دمج محاكى ثانٍ.

الفاعل المسجَّل على التشغيل هو مستخدم العرض المضبوط، أو فاعل مخصص باسم `webhook`. ترويسة `X-Archfactory-Actor` ليست مصادقة. `DemoActorResolver` يقول ذلك أصلًا، مع `TODO(real-integration)` لـ OIDC.

#### 2.4 المقاييس

`OllamaAiGateway.complete` يعيد نص الاستجابة فقط. قد تحمل Spring AI بيانات الاستخدام على استجابة الدردشة، وقد يحذفها Ollama. الخطة تضيف نتيجة مقاسة بجانب الدالة الحالية، من غير أن تغيّر سلوك `GenUiService` أو `ReviewService` أو الخط اليدوي:

- تبقى `AiGateway.complete(AiCall)` الدالة التي يستخدمها هؤلاء المستدعون الثلاثة.
- تُضاف `completeMeasured(AiCall)` وتعيد النص مع معرّف المزود واسم النموذج والكمون بالملي ثانية وعدد الرموز.
- `AuditingAiGateway` ينفّذ الاثنتين ويكتب صف التدقيق من البصمات كما اليوم.

حقول الرموز:

| الحقل | المعنى |
| --- | --- |
| `prompt_tokens` و`completion_tokens` و`total_tokens` | أعداد المزود حين يرسلها |
| `tokens_estimated` | `true` حين حُسب أي عدد محليًا لأن المزود حذف الاستخدام |

التقدير عند الحاجة هو `ceil(characterCount / 4)` على نص الطلب وعلى نص الإجابة، ومجموعهما للإجمالي. الواجهة وجدول المقارنة يظهران علم التقدير. الأعداد المقدَّرة لا تُسمّى استخدامًا مقيسًا. تشغيل المصنع الذي يعيد محاولة المراجعة (الحلقة الحالية من محاولتين) يجمع الكمون والرموز عبر المحاولات ويزيد عداد الأخطاء لكل فشل في المخطط.

تُخزَّن هذه الأرقام على صفوف المجال حتى تستطيع اللوحة الاستعلام عنها. صف التدقيق يخزّن بصمة سطر مقاييس واحد (`latencyMs` وأعداد الرموز و`tokensEstimated` والدرجة الإجمالية وصحة المخطط ومعرّف المزود واسم النموذج) مع `model_name` وحالة `SUCCESS` أو `FAILED`. السطر ليس نص الطلب. `audit_event` يبقى بلا عمود للنص.

#### 2.5 تدفق المقارنة

حزمة جديدة: `com.archfactory.benchmark`. هي وحدة المجال الجديدة الوحيدة. تستدعي `AiGateway` ولا تفتح عميل HTTP خاصًا بها.

`POST /api/benchmarks` يقبل مهمة (`FACTORY` أو `ADR_REVIEW`) ومعرّفَي نموذج أو أكثر و`dryRun`. `GET /api/benchmarks` و`GET /api/benchmarks/{id}` يعيدان التشغيل وصف نتيجة لكل نموذج.

- `ADR_REVIEW` يحسب درجة سجل واحد (النموذج عند `GET /api/samples/adr`، أو نصًا يرسله المستدعي) عبر `ChecklistLoader` و`ReviewResponseValidator` نفسيهما. التشغيل الجاف لا يدرج صف `adr_review`، حتى لا تنشئ المقارنة عمل اعتماد إلا إذا طلب المستدعي تخزين مراجعة صراحة. الافتراضي عدم التخزين.
- `FACTORY` يشغّل خطوات النموذج من الحلقة الآلية لمعرّف عنصر عمل. التشغيل الجاف يعيد خطة وهيكلًا ونص سجل ثابتين ولا يستدعي Ollama. لا يفتح طلب الدمج المحاكى إلا حين يكون `dryRun` بالقيمة false. التشغيل الجاف لا يدّعي وجود طلب دمج.
- التشغيل الجاف هو مسار الاختبارات. يعيد درجات ثابتة لمعرّفات القائمة الخمسة، وأعداد رموز ثابتة مع `tokensEstimated=false` لأنها تثبيتات، وكمونًا ثابتًا. `mvn verify` يبقى بلا Ollama وبلا Postgres وبلا مفاتيح، مثل `FactoryPipelineTest` و`FakeAiGateway`.
- التشغيل الحي يستدعي `RoutingAiGateway`. كل نموذج مختار صف نتيجة: الكمون، ورموز الطلب والإكمال والإجمالي، وعلم التقدير، والدرجة الإجمالية، ودرجات البنود، وصحة المخطط، وعدد الأخطاء، وهل اكتمل النداء.

معدل النجاح على اللوحة هو صحة المخطط مع عدد أخطاء صفري عبر النماذج المختارة، مقسومًا على عدد النماذج. ليس معدل اعتماد.

#### 2.6 الموجّه

`AiConfiguration` اليوم يبني `AuditingAiGateway` حول `OllamaAiGateway` واحد. الحبة المقترحة هي `AuditingAiGateway` حول `RoutingAiGateway`. الموجّه هو التنفيذ الوحيد الذي يختار المزود. `OllamaAiGateway` يبقى الصنف الوحيد الذي يلمس `ChatClient` في Spring AI. صنف HTTP لاحق يعيش أيضًا في `com.archfactory.ai` ويستخدم `java.net.http.HttpClient`، لا حزمة مزود مستضاف، حتى يستطيع `pom.xml` الإبقاء على منع `GuardrailTest` لأسماء تلك الحزم.

قيود المزود تأتي من التكوين (`ArchFactoryProperties` ومتغيرات البيئة)، لا من جسم الطلب. كل قيد له معرّف، ونوع (`ollama` أو `openai-compatible`)، واسم نموذج، وعنوان أساس، و`approved`. النوع `ollama` محلي. ما عداه خارجي.

لا يُرسل النداء الخارجي إلا إذا صح الاثنان معًا: `ARCHFACTORY_ALLOW_EXTERNAL_PROVIDERS=true`، و`approved` لذلك المزود بالقيمة true. إذا كان أحدهما false يرمي الموجّه `ArchFactoryException` قبل فتح أي مقبس، ويضيف تدقيقًا بالإجراء `AI_PROVIDER_BLOCKED` والحالة `FAILED`. بصمة الدخل تغطي معرّف المزود واسم النموذج والسبب. نص الطلب لا يُكتب في جدول التدقيق ولا يُرسل.

الافتراضي في `.env.example` و`application.yml` وملف تعريف Compose المسمى `app`: العلم العام `false`، ولا مزود خارجي معتمد. العرض ما زال يصل إلى `http://localhost:11434` أو `http://ollama:11434`.

`AiCall` يكتسب معرّف نموذج اختياريًا. حين يغيب، يستخدم الموجّه `archfactory.ai.model` أي `llama3.1:8b`. الواجهة التوليدية والمصنع اليدوي والمراجعة اليدوية تبقى على هذا الافتراضي، فلا تتغير تلك الشاشات إلا إذا أضافت تغيير لاحق أداة اختيار.

#### 2.7 MCP للقراءة فقط

الحزمة المقترحة `com.archfactory.mcp` تُحمَّل فقط حين يكون `archfactory.mcp.enabled` بالقيمة `true` (المتغير `ARCHFACTORY_MCP_ENABLED`، والافتراضي `false`). النقل هو Streamable HTTP على الخادم الحالي، المسار `/mcp`، للاستخدام المحلي. لا عملية ثانية ولا أداة كتابة.

الأدوات والموارد:

| الاسم | السلوك |
| --- | --- |
| المورد `archfactory://checklist/default-adr-checklist` | يعيد `ChecklistLoader.load()`. الحمولة ما زالت تتضمن تحذير العنصر المؤقت. |
| الأداة `get_adr_checklist` | الوثيقة نفسها كنتيجة أداة. |
| الأداة `score_adr_readonly` | تحسب درجة النص مقابل القائمة. لا تدرج `adr_review` ولا `adr_embedding` ولا `factory_run` ولا `approval_decision`. لا تستدعي `GitLabClient` ولا `ApprovalService`. نداء النموذج يمر عبر `AiGateway`، فيكتسب `audit_event` صف بصمة واحدًا للإضافة فقط. هذه الإضافة سجل ADR-0003، وليست اعتمادًا. |
| الأداة `list_benchmark_results` | تقرأ صفوف `benchmark_result`. تعيد المقاييس، لا نصوص الطلب ولا هياكل الكود. |

أي اسم أداة آخر، بما فيه الاعتماد والرفض والدمج والنشر وبدء المصنع والحذف وإعادة تشغيل الويب هوك، يعيد خطأ ولا يستدعي أيًا من تلك الخدمات. التهيئة و`tools/list` تعلنان أدوات الجدول فقط.

تسجيل Cursor، لتحديث لاحق في README، حين يكون العلم مضاءً والخلفية على الاسترجاع المحلي:

```json
{
  "mcpServers": {
    "archfactory": {
      "url": "http://127.0.0.1:8080/mcp"
    }
  }
}
```

إذا كانت نسخة Cursor المثبّتة لا تدعم إلا خوادم stdio، يُغلَّف العنوان نفسه بوكيل محلي من stdio إلى HTTP. الخادم يرفض الكتابة في الحالتين. المقتطف لا يُضاف إلى المستودع في هذا التغيير، والعلم يبقى مطفأً، فمن ينسخه قبل وجود التنفيذ سيفشل الاتصال فقط.

#### 2.8 المخطط

```mermaid
flowchart TD
  subgraph entry [الدخول]
    Manual["POST /api/factory/runs\nحلقة اليوم الثاني بلا تغيير"]
    Auto["POST /api/factory/runs/automated\nالزر الثاني في FactoryPage"]
    Hook["POST /api/factory/webhooks/work-item\nالعلم مطفأ افتراضيًا"]
  end
  Manual --> Pipe["FactoryPipeline.run\nالخطوات الخمس الحالية"]
  Hook --> Closed{العلم مضاء والسر مضبوط؟}
  Closed -->|لا| Deny["404 أو 401\nتدقيق FAILED وبصمة فقط"]
  Closed -->|نعم| Auto
  Auto --> Load["AdoWorkItemClient أو حمولة WorkItem"]
  Load --> Gen["AiGateway: خطة وهيكل ومسودة سجل"]
  Gen --> Review["ReviewService مع default-adr-checklist"]
  Review --> Metrics["مقاييس factory_run\nكمون ورموز ودرجة ومخطط"]
  Metrics --> Audit["إضافة audit_event\nSHA-256 فقط"]
  Audit --> MR["GitLabClient.openDraft\nSIMULATED بلا دمج"]
  MR --> Wait["PENDING_APPROVAL"]
  Wait --> Human["POST /api/approvals/FACTORY_RUN/id\nوقرار REVIEW منفصل"]

  Bench["POST /api/benchmarks\nتشغيل جاف أو نماذج مختارة"] --> Router["RoutingAiGateway\nمختار النماذج الوحيد"]
  Router --> Ollama["OllamaAiGateway\nChatClient محلي"]
  Router --> Block["النداء الخارجي ممنوع\nما لم يُضأ العلمان"]
  Bench --> Rows["benchmark_run و benchmark_result"]
  Rows --> UI["صفحة المقارنة\nجدول وأعمدة وبطاقات"]
  Rows --> GenUi["SpecRenderer والقائمة المسموحة\nkpiCard و table و barChart"]
  MCP["GET/POST /mcp\nالعلم مطفأ افتراضيًا"] --> ReadOnly["القائمة، ودرجة بلا إدراج،\nومقاييس المقارنة"]
  ReadOnly --> Review
  ReadOnly --> Rows
```

### 3. الأثر على المكوّنات الحالية

لا يتغير أي ملف في هذا القسم ضمن طلب السحب الخاص بالوثيقة. الملاحظات هي أثر تنفيذ لاحق.

#### 3.1 بوابة الذكاء (`com.archfactory.ai`)

الأنواع الحالية: `AiGateway` (دالة واحدة، `complete`)، و`AiCall`، و`OllamaAiGateway`، و`AuditingAiGateway`. `AiConfiguration` يبني السلسلة. `OllamaAiGateway` موثّق على أنه الصنف الوحيد الذي يستدعي النموذج. المستدعون هم `FactoryPipeline` (ثلاثة نداءات)، و`ReviewService` (الدرجة وإعادة محاولة واحدة)، و`GenUiService` (المواصفة وإعادات المحاولة). الاختبارات تستخدم `FakeAiGateway` و`InMemoryAuditSink`.

الأثر لاحقًا:

- قد يحمل `AiCall` معرّف نموذج اختياريًا. الغياب يعني `ArchFactoryProperties.Ai.model` كما اليوم.
- `completeMeasured` إضافة. `complete` تبقى، و`FakeAiGateway` يبقى صالحًا للاختبارات الحالية. يُضاف مزيف مقاس لاختبارات المقاييس.
- `RoutingAiGateway` يصبح المفوَّض داخل `AuditingAiGateway`. `OllamaAiGateway` يبقى صنف ChatClient المحلي. يجب تحديث `GuardrailTest` في التغيير نفسه الذي يضيف صنف HTTP: يبقى `ChatClient` في `OllamaAiGateway` و`AiConfiguration` فقط، ويعيش صنف HTTP تحت `ai/`، ومصادر Java يجب ألا تحتوي `api.openai.com` أو `anthropic` أو `generativelanguage`، و`pom.xml` يجب ألا يحتوي أسماء حزم المزود المستضاف. عناوين الأساس تكوين، لا سلاسل ثابتة في الكود.
- رفض الخارجي يحدث في الموجّه قبل استدعاء صنف HTTP، ويُدقَّق بالإجراء `AI_PROVIDER_BLOCKED`.
- `AuditingAiGateway` يستمر في تسجيل اسم صنف الاستثناء فقط. `OllamaAiGateway` يتجنب أصلًا تسجيل نص الطلب لأن نص الاستثناء قد يعيده. صنف HTTP يلتزم القاعدة نفسها.
- ADR-0002 ما زال القرار المقبول. تنفيذ صنف HTTP لا يضيئه. إضاءته تتطلب ADR جديدًا يسجّل الاستثناء، وافتراضي العلم، والبيانات التي ستغادر الجهاز. حتى يُقبل ذلك القرار يبقى العلم مطفأً.

`GenUiService` ومسار المراجعة اليدوي يستمران في نداء `complete` على النموذج المحلي الافتراضي. لا يحتاجان وسيط مزود للإبقاء على سلوك اليوم.

#### 3.2 واجهة Angular والواجهة التوليدية (`frontend/`)

المسارات الحالية في `frontend/src/app/app.routes.ts`: `/` (`HomePage`) و`/review` و`/genui` و`/factory` و`/audit`. التنقل في `frontend/src/app/app.html`. نداءات HTTP في `ApiService` داخل `frontend/src/app/api.service.ts`. شاشة المصنع هي `frontend/src/app/pages/factory.page.ts`: اختيار عنصر العمل، و«Start factory run»، وقائمة الخطوات، والخطة، والهيكل، ومسودة السجل، و«Send ADR draft to review»، وعنوان طلب الدمج المحاكى، و`ApprovalBar` من النوع `FACTORY_RUN`. الواجهة التوليدية (`genui.page.ts` و`spec-renderer.ts` و`widgets.ts`) ترسم فقط `kpiCard` و`table` و`barChart` و`pieChart` و`filter` و`form` و`textBlock`. `UiSpecValidator` و`UnsafeText` يرفضان HTML والسكريبت والعناوين والمفاتيح الممنوعة مثل `href` و`innerHTML`. اختبار الواجهة الوحيد اليوم هو `app.spec.ts`، ويتحقق من ظهور اسم المنتج. `npm run build` هو الفحص المذكور في README.

الأثر لاحقًا:

- `ApiService` يكتسب `startAutomatedRun` وقائمة المقارنة وإنشاءها، وحقول المقاييس على `FactoryRun`. دالة `startRun` الحالية تبقى على `POST /api/factory/runs`.
- `FactoryPage` تبقي الزر الحالي وقائمة الخطوات. زر ثانٍ يستدعي المسار الآلي ويستطلع `GET /api/factory/runs/{id}` نفسه حتى تخرج الحالة من `RUNNING`. قائمة الخطوات تكبر حين يرسل الخادم `REVIEW_ADR` و`RECORD_METRICS`. الصفحة تعرض الدرجة الإجمالية، ودرجات البنود الخمسة، والكمون، وأعداد الرموز، وعلم التقدير، والمزود والنموذج، ونجاح المخطط أو فشله، والمراجعة المرتبطة، وعنوان طلب الدمج. `ApprovalBar` يبقى. الاعتماد ما زال يرسل إلى `/api/approvals/FACTORY_RUN/{id}` ولا يخفي قرار المراجعة المنفصل.
- صفحة جديدة `frontend/src/app/pages/benchmark.page.ts` على المسار `/benchmark`، ورابطها من `app.html`. الصفحة تحمّل `GET /api/benchmarks`، وتعرض جدول مقارنة، وترسم الكمون والرموز ودرجة السجل ومعدل النجاح بأسلوب `BarChartWidget` و`KpiCardWidget` الحالي (أو SVG نفسه الذي تستخدمه تلك المكوّنات). زر يرسل `POST /api/benchmarks` مع `dryRun: true` افتراضيًا في الواجهة حتى تعمل النقرة بلا نموذج حي. عنصر تحكم ثانٍ يستطيع اختيار نماذج Ollama المحلية حين يعلنها الخادم.
- دمج الواجهة التوليدية لا يمرّر صفوف المقارنة عبر النموذج افتراضيًا. صفحة المقارنة تبني `UiSpec` في المتصفح: بطاقة `kpiCard` لكل رقم عنوان، و`table` للنماذج، و`barChart` للكمون وآخر لدرجة السجل. التسميات والقيم نص عادي حتى تمر من `UnsafeText`. المواصفة تُسلَّم إلى `SpecRenderer` الحالي. لا تُخزَّن ولا تُعتمد إلا إذا استخدم الشخص مسار التوليد الحالي، وهو ما زال يعيد `PENDING_APPROVAL`. زر اختياري «اطلب من النموذج أن يروي المقارنة» يمكنه لاحقًا نداء `POST /api/genui/specs`. النداء يبقى على البوابة المحلية، والمواصفة تبقى قيد الموافقة. هذا الزر ليس شرطًا للوحة.
- `HomePage` يمكنها أن تكتسب جملة عن التشغيل الآلي والمقارنة. بطاقات اليوم الأول والثاني والثالث تبقى، فيبقى لنص العرض الحالي موضع على الصفحة الرئيسية.
- `app.spec.ts` يكتسب اختبارًا بأن قالب المصنع يحتوي الإجراء الآلي، وأن مواصفة مقارنة تستخدم أنواع المكوّنات المسموحة فقط. `npm run build` و`npm test` يبقيان بوابة الواجهة.

قائمة الأنواع المسموحة لا تكبر لهذا العمل. مخطط مقارنة يحتاج نوع مكوّن جديدًا هو قرار منفصل، لأن `UnsafeText` ومخطط JSON هما حد الحقن في الواجهة التوليدية.

#### 3.3 PostgreSQL وpgvector

`backend/src/main/resources/db/migration/V1__init.sql` هو الهجرة الوحيدة. الجداول: `adr_review` و`adr_embedding` و`ui_spec` و`factory_run` و`approval_decision` و`audit_event`. اختبار `GuardrailTest.migrationIsAppendOnlyAndEnablesPgvector` يقرأ `V1__init.sql` بحثًا عن `vector` ومشغّلات التدقيق الثلاثة وعبارة `append-only`. إعداد Hibernate `ddl-auto` هو `validate`.

لا يُعدَّل `V1__init.sql`. تُضاف `V2__factory_metrics_and_benchmark.sql`.

أعمدة مقترحة على `factory_run`، كلها تقبل الفراغ حتى تبقى الصفوف الحالية صالحة:

- `automated` من نوع boolean
- `provider_id` من نوع varchar
- `latency_ms` من نوع bigint
- `prompt_tokens` و`completion_tokens` و`total_tokens` من نوع integer
- `tokens_estimated` من نوع boolean
- `adr_score` من نوع double precision
- `schema_valid` من نوع boolean
- `error_count` من نوع integer
- `webhook_delivery_id` من نوع varchar، فريد حين لا يكون فارغًا

`status` يبقى داخل القيد الحالي (`RUNNING` و`PENDING_APPROVAL` و`APPROVED` و`REJECTED` و`FAILED`). `linked_review_id` يشير أصلًا إلى `adr_review`.

جداول جديدة:

- `benchmark_run`: المعرّف، ونوع المهمة (`FACTORY` أو `ADR_REVIEW`)، و`dry_run`، والحالة، و`created_by`، و`created_at`. بلا عمود لنص الطلب وبلا عمود لنص السجل. يمكن تخزين SHA-256 لمدخل المهمة إذا احتاج تدقيق لاحق إلى الربط، بطول الثماني والستين نفسه في `audit_event.input_sha256`.
- `benchmark_result`: المعرّف، و`benchmark_run_id`، و`provider_id`، و`model_name`، و`local`، وأعمدة الكمون والرموز المطابقة لمقاييس المصنع، و`tokens_estimated`، و`overall_score`، و`criterion_scores_json` (معرّفات القائمة الخمسة فقط)، و`schema_valid`، و`error_count`، و`finished`، و`created_at`.

`adr_embedding` بلا تغيير. المقارنات لا تكتب متجهات. تعليق `TODO(real-integration)` على ذلك العمود يبقى مهمة تضمين محلي. pgvector يبقى مثبّتًا وغير مستخدم، وهذا سلوك النسخة الأولية الحالي.

`criterion_scores_json` يحمل درجات وتعليقات قصيرة قبلها `ReviewResponseValidator` أصلًا. لا يحمل سجل القرار المصدر. مصدر المراجعة الحقيقية يبقى `adr_review.adr_markdown` لأن الإنسان يقرأه. مقارنة التشغيل الجاف لا تنسخ ذلك النص إلى `benchmark_result`.

#### 3.4 سجل `audit_event` للإضافة فقط

أعمدة الجدول: المعرّف، و`timestamp`، والفاعل، و`action_type`، والوحدة، و`target_id`، و`model_name`، و`input_sha256`، و`output_sha256`، والحالة. الحالة `SUCCESS` أو `FAILED` فقط. `AuditEvent` موسوم بـ `@Immutable`. `AuditEventStore` فيه إدراج واستعلامات قراءة، بلا تحديث ولا حذف. `AuditRecorder.toRecord` يبصم عبر `Sha256Hex.ofNullable`. المشغّلات `audit_event_no_update` و`audit_event_no_delete` و`audit_event_no_truncate` تستدعي `archfactory_reject_audit_mutation`. الصلاحيات مسحوبة أيضًا. المشغّل هو الضابط الذي يعمل مع مستخدم العرض ذي صلاحية المدير، كما يقول ADR-0003.

الأثر لاحقًا:

- لا يُضاف عمود لنص الطلب أو الاستجابة أو الكود. لا تُسقَط المشغّلات ولا تُستبدل. V2 يجب ألا يذكر `UPDATE` أو `DELETE` على `audit_event`.
- أنواع الإجراءات الجديدة سلاسل في `action_type` الحالي بطول varchar(100). الأسماء المقترحة: `FACTORY_AUTOMATED_COMPLETE` و`FACTORY_AUTOMATED_FAILED` و`FACTORY_WEBHOOK_REJECTED` و`AI_PROVIDER_BLOCKED` و`BENCHMARK_RECORDED` و`MCP_SCORE_READONLY`. أسماء الوحدات تناسب varchar(100) الحالي: `factory` و`ai` و`benchmark` و`mcp`.
- الأرقام تعيش على `factory_run` و`benchmark_result`. بصمة مخرجات التدقيق دليل على سطر المقاييس، لا مصدر الرسم. الرقم الخطأ يُصحَّح بصف تدقيق جديد، لا بتعديل الصف القديم.
- `AuditingAiGateway` يبقى كاتب نداءات النموذج. كود الميزة يضيف `AuditCommand` الخاص به لنتيجة الخط وللمزود المرفوض ولرفض الويب هوك، بالطريقة التي يضيف بها `FactoryService` أصلًا `FACTORY_RUN_READY` و`FACTORY_RUN_FAILED`.
- أداة MCP المسماة `score_adr_readonly` قد تضيف صف تدقيق واحدًا حين تستدعي النموذج. يجب ألا تعدّل صفًا أقدم. إذا قرر الفريق لاحقًا أن MCP لا يكتب أبدًا، تُسقط تلك الأداة وتبقى `get_adr_checklist` و`list_benchmark_results`، وهما قراءة. القسم 5 يسجّل هذا الخيار مفتوحًا.
- `GET /api/audit` يبقى العارض. صفحة التدقيق لا تحتاج واجهة جديدة لإظهار أنواع الإجراءات الجديدة.

#### 3.5 بوابة الاعتماد البشري

`POST /api/approvals/{type}/{id}` في `ApprovalController` هو مسار الإنهاء الوحيد. `ApprovalService` يحمّل `AdrReview` أو `UiSpecEntity` أو `FactoryRun`، ويشترط `PENDING_APPROVAL`، ويكتب `approval_decision`، ويضيف `APPROVAL_DECISION` واسم المراجع هو الفاعل. الملاحظة المعادة لتشغيل المصنع تقول أصلًا إن القرار لا يدمج ولا ينشر. `ensurePending` يرفض قرارًا ثانيًا.

الأثر لاحقًا:

- المنفّذ الآلي يستدعي مسار `FactoryRun.complete` نفسه، وهو يضع `PENDING_APPROVAL`، ولا يستدعي `decide`.
- لا حاجة إلى `ApprovalTargetType` جديد للمقاييس أو المقارنات أو MCP. المقارنات قياسات، لا مخرجات تنتظر اعتمادًا. إذا أراد منتج لاحق أن يعتمد إنسان مقارنة قبل عرضها، فذلك نوع هدف جديد وADR جديد، وليس جزءًا من هذه الخطة.
- المراجعة المرتبطة تبقى بوابة ثانية. شاشة المصنع يجب ألا ترسل `APPROVE` لنوع `REVIEW` لمجرد اعتماد التشغيل.
- تسليم الويب هوك يجب ألا يحمل حقل قرار يكرمه `ApprovalService`.
- MCP يجب ألا يستدعي `ApprovalService`. اختبار يفشل إذا وصلت أداة باسم `approve` إلى `decide`.

### 4. خطة الطرح على مراحل

كل مرحلة تغيير لاحق. هذه الوثيقة هي المرحلة 0. أعلام الميزات تُطفأ افتراضيًا في `application.yml` و`.env.example` وخدمة Compose المسماة `app`. الاختبارات تبني الأعلام في الذاكرة ولا تقرأ ملف `.env` الخاص بالمطور.

#### المرحلة 0 — هذه الوثيقة

تنشر الخطة فقط. بلا تغيير في Java أو TypeScript أو SQL أو `pom.xml` أو `package.json` أو Compose.

التحقق: الفرق بلا كود تطبيق. `docs/architecture/overview.md` هي ملاحظة المعمارية السابقة بعد نقلها، مع تحديث رابطين في README، لأن `docs/architecture.md` لا يستطيع أن يبقى ملفًا بجانب مجلد `docs/architecture/`.

#### المرحلة 1 — الخط المحلي الآلي

ما يُشحن:

- `POST /api/factory/runs/automated` وزر شاشة المصنع.
- الخطوات الآلية في القسم 2.2، بما فيها المراجعة والمقاييس وطلب الدمج المحاكى والتوقف عند `PENDING_APPROVAL`.
- أعمدة V2 التي تقبل الفراغ وحقول `FactoryRun` المقابلة.
- إجراءات تدقيق لنتيجة التشغيل الآلي.
- `POST /api/factory/runs` اليدوي وزر `submit-review` بلا تغيير.

يبقى خلف الأعلام، والمسارات غائبة ما دامت الأعلام مطفأة:

- `ARCHFACTORY_WEBHOOKS_ENABLED=false`
- `ARCHFACTORY_ALLOW_EXTERNAL_PROVIDERS=false`
- `ARCHFACTORY_MCP_ENABLED=false`

بوابة التحقق:

- `cd backend && mvn verify` مع `FakeAiGateway`. التأكيد على أسماء الخطوات الآلية وترتيبها، و`PENDING_APPROVAL`، ومعرّف مراجعة مرتبط، وحقول المقاييس، وعنوان يحتوي `SIMULATED-`، و`merged=false`، وبصمات تدقيق بطول 64، وغياب نص الطلب من سجلات التدقيق.
- عنصر العمل المجهول ما زال يفشل في `FETCH_WORK_ITEM` ولا يستدعي النموذج، كما يشترط `FactoryPipelineTest` أصلًا للمسار اليدوي.
- `ApprovalServiceTest` ما زال يبيّن أن واجهة الاعتماد وحدها تنهي التشغيل، وأن الإنهاء لا يستدعي GitLab.
- `cd frontend && npm run build` ثم `npm test`.
- فحص النص اليدوي: «Start factory run» في اليوم الثاني ما زال يتوقف قبل المراجعة. الزر الجديد يكمل عبر المراجعة وما زال يظهر شريط الاعتماد.

#### المرحلة 2 — الموجّه المحلي ولوحة المقارنة

ما يُشحن:

- `RoutingAiGateway` مع نموذج Ollama محلي واحد أو أكثر من التكوين. النموذج الافتراضي يبقى `llama3.1:8b`.
- يمكن تحليل قيود مزود خارجي، وكل نداء خارجي يصطدم بـ `AI_PROVIDER_BLOCKED` ما دام العلم العام مطفأً.
- `com.archfactory.benchmark`، وجداول V2 أو V3 إذا كانت المرحلة 1 قد استخدمت V2، ومسارات المقارنة الثلاثة.
- تثبيتات التشغيل الجاف حتى لا تحتاج الاختبارات المستمرة إلى نموذج.
- المسار `/benchmark` ومسار الرسم في الواجهة التوليدية المذكور في القسم 3.2.
- تحديث `GuardrailTest` في التغيير نفسه، وفق قواعد القسم 3.1. لا يُضعَف الاختبار في طلب سحب أسبق.

يبقى مطفأً:

- العلم الخارجي العام وعلم `approved` لكل مزود.
- الويب هوك.
- MCP.
- Compose لا يضبط العلم الخارجي على true.

بوابة التحقق:

- اختبار وحدة يختار معرّف مزود خارجي، ويتوقع الخطأ، ويتوقع عدم لمس عميل HTTP، ويتوقع صف تدقيق واحدًا بالإجراء `AI_PROVIDER_BLOCKED` لا يحتوي نص الطلب.
- مقارنة تشغيل جاف بمعرّفَي نموذج تخزّن صفَّي `benchmark_result` فيهما الكمون والرموز ودرجات البنود الخمسة وصحة المخطط وعدد الأخطاء.
- اختبار حي غير مطلوب داخل `mvn verify`. ملاحظة يدوية تستطيع شرح توجيه وسمين محليين إلى Ollama.
- الواجهة: عرض المقارنة يُرسم بصفوف تثبيت، ومواصفة `UiSpec` الناتجة تستخدم الأنواع المسموحة فقط.
- `ReviewServiceTest` و`GenUiServiceTest` و`FactoryPipelineTest` تنجح على `complete`، لا على شبكة.

#### المرحلة 3 — المزود الخارجي يبقى بوابة مغلقة

هذه المرحلة لا تضيء العلم. هي بوابة القرار أمام أي استخدام في بيئة معزولة.

لا يُشحن التمكين إلا إذا قبل الفريق ADR جديدًا (الرقم المقترح 0004) يقيّد أثر ADR-0002 القائل بغياب أي مسار خارجي، وذلك لمزود مسمى وعنوان أساس مسمى وفئة بيانات مسماة (نص عرض اصطناعي في مقابل أي شيء قد يكون بيانات عميل أو دفع). يجب أن يقول القرار إن افتراضي العلم يبقى false في المستودع.

حتى يُقبل ذلك القرار، عميل المرحلة 2 المرفوض هو نهاية قصة الخارجي. يجوز أن يوثّق `.env.example` المتغير بالقيمة `false` وتعليقًا بأن `true` ممنوع بلا القرار. لا يُرفع أي رمز سري.

بوابة التحقق إذا قُبل القرار وضُبطت بيئة معزولة خارج افتراضيات هذا المستودع:

- تُعاد اختبارات المنع من المرحلة 2 والعلم مطفأ.
- اختبار منفصل والعلمان مضاءان يستخدم خادم HTTP وهميًا، لا مزودًا حقيقيًا، ويتأكد أن مضيف الطلب يساوي عنوان الأساس المضبوط.
- التدقيق ما زال بصمات فقط.
- تشغيل المصنع عبر ذلك المزود ما زال ينتهي عند `PENDING_APPROVAL` وما زال يستخدم `SimulatedGitLabClient` ما لم يُغيَّر وضع GitLab. `RestGitLabClient` يبقى الكعب الذي لا يتصل وعليه `TODO(real-integration)`.

#### المرحلة 4 — MCP للقراءة فقط

تُشحن `com.archfactory.mcp` تحت العلم، وأدوات القسم 2.7، ومقتطف `.cursor/mcp.json` في README باللغتين.

يبقى مطفأً في Compose وفي `.env.example`.

بوابة التحقق:

- العلم مطفأ: `/mcp` يعيد 404، وسياق التطبيق لا يحمّل متحكّم MCP.
- العلم مضاء: `tools/list` يعيد فقط `get_adr_checklist` و`score_adr_readonly` و`list_benchmark_results`.
- نداء أداة باسم `approve` أو `merge` أو `openDraft` أو `start` يعيد خطأ. `ApprovalService` و`GitLabClient` لا يصلهما نداء.
- `score_adr_readonly` لا تستدعي `AdrReviewRepository.save`. إذا استدعت النموذج فهناك صف تدقيق جديد ولا صف `adr_review` جديد.
- `list_benchmark_results` تعيد المقاييس ولا تعيد `adr_markdown` ولا `code_stub`.
- `mvn verify` و`npm run build` و`npm test` تبقى ناجحة. الواجهة لا تحتاج شاشة MCP.

### 5. أسئلة مفتوحة ومخاطر

**ADR-0002 في مقابل موجّه متعدد النماذج.** القرار المقبول يقول إن كل التوليد يمر عبر `OllamaAiGateway`، وإن النموذج المستضاف رُفض حتى لا يُوجَّه العرض إليه بتغيير عنوان. عنوان الأساس القابل للتكوين هو ذلك المسار المرفوض بعينه. التخفيف هو العلم المزدوج، والافتراضي المطفا، والتدقيق عند النداء المرفوض، وADR جديد قبل أن يضبط أحد العلم. حتى يوجد ذلك القرار، عبارة «متوافق مع واجهة OpenAI» في هذه الخطة تصميم مغلق لا تكامل مضاء. السؤال المفتوح: هل يريد الفريق صنف HTTP في المستودع أصلًا والعلم مطفأ، أم الموجّه واختبار المنع مع نوع خارجي وهمي فقط؟ التوصية: لا يُدخل الصنف إلا حين يستطيع اختبار المنع إثبات أنه لا يُستدعى. لا تُضاف حزمة مزود.

**Ollama المحلي يبقى الافتراضي.** `OLLAMA_BASE_URL` و`ARCHFACTORY_AI_MODEL` يبقيان مسار العرض. النماذج المحلية الإضافية وسوم Ollama إضافية على المضيف نفسه، تُسحب بالطريقة التي تسحب بها `ollama-pull` نموذجًا واحدًا اليوم. ليست خارجية. السؤال المفتوح: أي وسم محلي ثانٍ يستحق مساحة القرص في العرض. الخطة لا تختار وسمًا. التشغيل الجاف يغطي الاختبارات المستمرة في الحالتين.

**مصادقة الويب هوك.** سر الترويسة المشترك عنصر مؤقت. تعليق `TODO(real-integration)` يجب أن يسمي المخطط الحقيقي قبل إضاءة العلم في أي بيئة مشتركة. المخاطر إذا تُخطي ذلك: كل من يصل إلى المنفذ 8080 يستطيع بدء تشغيلات، وملء `factory_run` بنص يختاره المهاجم، واستهلاك وقت النموذج المحلي. الفشل المغلق عند سر فارغ إلزامي. لا يُسجَّل المسار حين يكون العلم مطفأً. السؤال المفتوح: هل الويب هوك الوارد مكانه في هذا العرض أصلًا. زر المصنع يسلّم الحلقة نفسها بلا مسار عام جديد. التوصية: يُنفَّذ الزر في المرحلة 1، ويبقى الويب هوك غير منفَّذ حتى يُحدَّد التحقق من التوقيع. اسم المسار في هذه الخطة هو العقد إذا بُني لاحقًا.

**حقن التعليمات.** أوصاف عناصر العمل وأجسام الويب هوك تُضم إلى النصوص عبر `WorkItem.forPrompt` و`FactoryPrompts`. `UnsafeText` يحمي JSON الواجهة التوليدية وJSON المراجعة. لا ينظّف نص الطلب. وصف خبيث قد يحاول إبطال القائمة أو يطلب من النموذج إخراج أمر دمج. تخفيفات تبقى متوافقة مع الكود الحالي: ملف القائمة ونصوص النظام تبقى على الخادم، والنموذج لا يختار الخطوة التالية، ومخرجات المراجعة يجب أن تُحلَّل كـ JSON القائمة، وهيكل الكود يُخزَّن ولا يُترجم ولا يُنفَّذ، وجسم طلب الدمج يبقى الجملة الثابتة التي يستخدمها الخط أصلًا («ArchFactory simulated draft. Do not merge.»)، والويب هوك لا يستطيع ضبط الفرع على مسار اعتباطي خارج المعرّف المستخدم أصلًا في `archfactory/{id}-…`. السؤال المفتوح: هل يُشغَّل `UnsafeText.problem` على حقول وصف الويب هوك وتُرفض العناوين هناك. يجب فحص عناصر العمل النموذجية قبل إضاءة تلك القاعدة حتى لا تفشل بيانات المحاكاة.

**لا دمج آلي ولا نشر.** `GitLabClient` بلا عملية دمج. `RestGitLabClient` يرمي استثناءً ولا يتصل. الخط يرفض أصلًا نتيجة مدمجة أو ليست مسودة. اعتماد تشغيل المصنع يجب أن يبقى تغيير حالة على `factory_run` فقط. لا سؤال مفتوح في الآلية. الخطر تغيير لاحق «يستدرك» فينادي GitLab من `ApprovalService`. اختبار المرحلة 1 يبقي التأكيد على أن خدمة الاعتماد بلا اعتماد على GitLab.

**تسريب البيانات الشخصية والكود.** `factory_run` يخزّن الخطة والهيكل ومسودة السجل كاملة. `adr_review` يخزّن `adr_markdown` كاملًا. هذا مقصود حتى يقرأ الإنسان، وADR-0003 يقول إن هذين الجدولين ليسا سجل التدقيق. الخطر الجديد هو نسخ ذلك النص إلى مواضع أكثر. صفوف المقارنة يجب ألا تفعل ذلك. نتائج قوائم MCP يجب ألا تفعل ذلك. صفوف التدقيق يجب ألا تفعل ذلك. تعليقات المراجعة التي تعيدها `score_adr_readonly` قد تعيد صياغة السجل رغم ذلك. السؤال المفتوح: هل تعيد تلك الأداة الدرجات فقط وتُسقط التعليقات، لتقليل ما يصل إلى نص Cursor؟ التوصية: إعادة معرّف البند والدرجة وتعليق قصير، وعدم إعادة النص المرسَل. المستدعي يملك النص أصلًا.

**تقدير الرموز.** مقارنة تخلط أعداد Ollama المقيسة مع تقدير `chars/4` ستضلّل مقارنة في بيئة تقنية مالية. علم التقدير إلزامي. السؤال المفتوح: هل تخفي اللوحة الإجماليات المقدَّرة من المخطط العمودي وتظهرها في الجدول فقط. التوصية: الرسم للقيم المقيسة، والقيم المقدَّرة في الجدول والعلم ظاهر.

**بوابتان بشريتان.** الحلقة الآلية تنشئ تشغيل مصنع قيد الموافقة ومراجعة قيد الموافقة. هذا يطابق الانقسام الحالي ويتجنب نقرة واحدة تعتمد درجة أمن ضعيفة. السؤال المفتوح: قد يريد نص العرض نقرة واحدة. التوصية: الإبقاء على البوابتين. الواجهة تستطيع جمعهما على شاشة واحدة حتى لا يبدو العرض منتجين.

**إضافة التدقيق في MCP في مقابل «للقراءة فقط».** إضافة `audit_event` كتابة. وهي أيضًا الضابط الذي يشترطه ADR-0003 لنداء النموذج. السؤال المفتوح لمراجعة الأمن: هل هذه الإضافة مقبولة على أداة تُسمّى للقراءة فقط؟ التوصية: نعم، إضافة واحدة، وبلا إدراج في جداول المجال. إذا كانت الإجابة لا، يُشحن MCP بلا `score_adr_readonly`. حساب الدرجة يبقى على `POST /api/reviews`، وهو أصلًا يخزّن مراجعة قيد الموافقة عن قصد.

**ترويسة الفاعل.** `X-Archfactory-Actor` و`ARCHFACTORY_DEMO_USER` اسما عرض. يجب ألا يخوّلا الاعتماد، ولا قبول الويب هوك، ولا تجاوز المزود الخارجي، ولا MCP. OIDC ما زال `TODO(real-integration)` على `DemoActorResolver`.

**عدم الحتمية.** `llama3.1:8b` غير حتمي، وREADME يقول أصلًا بالرجوع إلى سجل النموذج حين تبدو مسودة مولَّدة قوية بالصدفة. مقارنات النماذج الحية ستتحرك بين التشغيلات. ليست بوابة إصدار. التشغيل الجاف هو البوابة داخل `mvn verify`.

**قائمة مؤقتة.** الدرجات درجات عرض. `default-adr-checklist.json` يقول `TEMPORARY PLACEHOLDER`. المقارنة يجب أن تظهر معرّف القائمة وإصدارها (`0.1.0-placeholder`) حتى لا تُؤخذ المقارنة على أنها قائمة المعمارية والبحث والتطوير الرسمية.

**مخاطر هجرة المخطط.** `ddl-auto: validate` يرفض الإقلاع إذا افترق الكيان عن V2. المرحلة 1 والمرحلة 2 تنزلان الهجرة والكيان في التغيير نفسه. الاختبارات التي لا تشغّل Flyway، وهذا أسلوب اختبارات الوحدة الحالي، لن تلتقط ذلك. وظيفة لاحقة في التكامل المستمر تقلع Postgres ستلتقطه. ليست مطلوبة لتصميم الميزة، وهذه الخطة لا تضيفها في المرحلة 0.

**كشف المنافذ.** Compose ينشر Postgres على `5432` وOllama على `11434` والخلفية على `8080` والواجهة على `8088` حين يكون ملف التعريف `app` مضاءً. المسارات الجديدة ترث ذلك. الإطفاء الافتراضي هو ما يمنع الويب هوك وMCP من أن يصبحا جزءًا من `docker compose --profile app up --build`.
