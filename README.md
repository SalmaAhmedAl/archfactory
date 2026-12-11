# ArchFactory

The software factory that builds and reviews architecture.

## Vision

Automate the software engineering lifecycle:

- Requirements analysis
- Architecture design and review
- Development assistance
- Code review
- Quality and security validation

ArchFactory is a local demo for a fintech Architecture & R&D team. An architect describes a screen, starts from a work item, or pastes an ADR. A **local** Ollama model drafts the artifact. A **human** approves or rejects it. Nothing is merged and nothing is deployed.

This repository is an MVP. The checklist, the ADR template, Azure DevOps, and GitLab are placeholders. Search the repo for `TODO(real-integration)` and `TEMPORARY PLACEHOLDER` before using it for a real decision.

The project targets **Java 17**. **Java 21 works too** (the build is bytecode 17).

---

## English

### What this is

Three flows share one backend and one audit log:

1. **Generative UI.** A sentence becomes a JSON screen spec. The Angular app renders it through a component registry.
2. **Software factory.** A mocked Azure DevOps work item becomes a plan, a Java stub, an ADR draft, and a **simulated draft** merge request.
3. **ADR review.** The local model scores the ADR against a checklist. The sample ADR is written so security and non-functional requirements score poorly.

Every model call is appended to `audit_event`. Every artifact starts at `PENDING_APPROVAL` (a factory run is `RUNNING` only while the steps are in progress). `POST /api/approvals/{type}/{id}` is the only way to approve or reject.

### Architecture

```mermaid
flowchart LR
  User[Architect] --> UI[Angular UI]
  UI --> API[Spring Boot modular monolith]
  API --> AI[AI gateway]
  AI --> Ollama[Ollama llama3.1 local]
  API --> PG[(PostgreSQL + pgvector)]
  API --> ADO[ADO client mock]
  API --> GL[GitLab client simulated]
  API --> Audit[Append-only audit]
```

| Module | Package | Role |
| --- | --- | --- |
| AI gateway | `com.archfactory.ai` | The only code that talks to the model, via Spring AI and Ollama |
| Review | `com.archfactory.review` | Checklist scores for an ADR |
| Generative UI | `com.archfactory.genui` | JSON spec, schema validation, versions |
| Factory | `com.archfactory.factory` | Plan, code stub, ADR draft, draft MR |
| Approval | `com.archfactory.approval` | Human approve / reject |
| Audit | `com.archfactory.audit` | Insert and read only |
| Azure DevOps | `com.archfactory.integration.ado` | Mock client, plus a non-calling REST stub |
| GitLab | `com.archfactory.integration.gitlab` | Simulated draft MR, plus a non-calling REST stub |

A longer note is in [docs/architecture/overview.md](docs/architecture/overview.md). ADRs for the MVP itself:

- [docs/adr/0001-modular-monolith.md](docs/adr/0001-modular-monolith.md)
- [docs/adr/0002-local-only-ai.md](docs/adr/0002-local-only-ai.md)
- [docs/adr/0003-append-only-audit.md](docs/adr/0003-append-only-audit.md)

### Prerequisites

- Java 17 or 21, Maven 3.9+
- Node.js 22 (Angular 22)
- Docker with Compose
- About 8 GB of free RAM if you load `llama3.1:8b`, and several GB of disk for the model weights

No API key is required. Do not point the AI gateway at an external provider.

### Setup

From the repository root:

```bash
cp .env.example .env
docker compose up -d
docker compose logs -f ollama-pull
```

`docker compose up -d` starts PostgreSQL with pgvector, Ollama, and a one-shot `ollama-pull` service that pulls `llama3.1:8b` (or `ARCHFACTORY_AI_MODEL`). Wait until that log prints `Model ready`. You can pull again by hand:

```bash
docker compose exec ollama ollama pull llama3.1:8b
```

Backend (port 8080):

```bash
cd backend
mvn spring-boot:run
```

Frontend (port 4200, proxying `/api` to the backend):

```bash
cd frontend
npm install
npm start
```

Open http://localhost:4200.

To run the backend and frontend in containers as well (UI on port 8088):

```bash
docker compose --profile app up --build
```

The day-to-day demo path is Compose for Postgres and Ollama, then Maven and `npm start` for the app.

### Configuration

| Variable | Default | Purpose |
| --- | --- | --- |
| `ARCHFACTORY_AI_MODEL` | `llama3.1:8b` | Ollama model name. Also `spring.ai.ollama.chat.options.model` in `backend/src/main/resources/application.yml` |
| `OLLAMA_BASE_URL` | `http://localhost:11434` | Local Ollama. Inside Compose the backend uses `http://ollama:11434` |
| `DATABASE_URL` | `jdbc:postgresql://localhost:5432/archfactory` | Postgres |
| `POSTGRES_USER` / `POSTGRES_PASSWORD` / `POSTGRES_DB` | `archfactory` | Local demo database only. Not a production secret |
| `ARCHFACTORY_DEMO_USER` | `demo.architect` | Actor used when `X-Archfactory-Actor` is absent |
| `ARCHFACTORY_ADO_MODE` | `mock` | `rest` selects the non-calling stub |
| `AZURE_DEVOPS_ORG` / `AZURE_DEVOPS_PROJECT` / `AZURE_DEVOPS_PAT` | empty | Read-only PAT, only after the stub is implemented |
| `ARCHFACTORY_GITLAB_MODE` | `simulated` | `rest` selects the non-calling stub |
| `GITLAB_BASE_URL` / `GITLAB_PROJECT_ID` / `GITLAB_TOKEN` | empty | Sandbox token without merge permission, only after the stub is implemented |
| `ARCHFACTORY_AI_ROUTING_MODE` | `default` | `auto` lets the router pick the best approved model from benchmark history. Empty history falls back to the local default |
| `ARCHFACTORY_ALLOW_EXTERNAL_PROVIDERS` | `false` | External providers also need `approved=true`. A blocked call is audited and the prompt is not sent |
| `ARCHFACTORY_WEBHOOKS_ENABLED` | `false` | `POST /api/factory/webhooks/work-item`. Off returns 404 |
| `ARCHFACTORY_WEBHOOK_SECRET` | empty | Temporary shared secret. `TODO(real-integration)`: provider HMAC. An empty secret never means allow |
| `ARCHFACTORY_MCP_ENABLED` | `false` | Read-only MCP at `POST /mcp`. Off returns 404 |

Copy [`.env.example`](.env.example). Do not commit a filled-in `.env`.

### Automated factory, benchmarks, and Cursor MCP

The manual factory button is unchanged. **Run full automated pipeline** calls `POST /api/factory/runs/automated` and, without further clicks, loads the work item, drafts the plan, Java stub, and ADR, scores the ADR, records latency and tokens, opens a simulated draft merge request, and stops at `PENDING_APPROVAL`.

`POST /api/factory/webhooks/work-item` does the same loop only when `ARCHFACTORY_WEBHOOKS_ENABLED=true` and the shared secret matches. The handler is marked `TODO(real-integration)` for real HMAC verification.

The AI gateway remains the only path to a model. `RoutingAiGateway` chooses among configured local Ollama models. A `compatible-http` provider (Grok, OpenAI, LiteLLM, or another chat-completions server) is called only when `ARCHFACTORY_ALLOW_EXTERNAL_PROVIDERS=true` and that provider's `approved` is true. Otherwise the call is rejected with `AI_PROVIDER_BLOCKED` before any socket opens.

The Benchmark screen compares two or more models on latency, tokens, ADR score, and schema pass rate. Dry-run is deterministic and does not call a model. Every factory ADR is also recorded with subject `ArchFactory`, and the screen shows that score over time. Routing mode `auto` reads those scores and pass rates and selects the best currently approved model, falling back to local Ollama when there is no history. `GET /api/ai/routing` shows the choice and the rationale. The decision is appended to `audit_event` as hashes, not prompt text.

Generative UI can render the same comparison with the existing allow-list (`kpiCard`, `table`, `barChart`, `pieChart`).

Cursor can use ArchFactory as a read-only MCP server when the flag is on and the API is on loopback. Add this to `.cursor/mcp.json` in the project you have open (do not commit a secret):

```json
{
  "mcpServers": {
    "archfactory": {
      "url": "http://127.0.0.1:8080/mcp"
    }
  }
}
```

Tools: `get_adr_checklist`, `score_adr_readonly`, `list_benchmark_results`, `get_self_benchmark_trend`, `get_routing_recommendation`. There is no approve, merge, or factory-start tool. `score_adr_readonly` does not insert an `adr_review` row. If Cursor only accepts a stdio server, point a local stdio-to-HTTP proxy at that same URL. The server still refuses writes.

### Placeholders and TODOs

| Location | What to replace |
| --- | --- |
| `backend/src/main/resources/checklists/default-adr-checklist.json` | `_note` says **TEMPORARY PLACEHOLDER**. Swap in the team's official ADR checklist |
| `templates/adr-template.md` | **TEMPORARY PLACEHOLDER** for the official ADR template |
| `sample-data/ado/work-items.json` | Synthetic Harbor Pay work items. Not real Azure DevOps data |
| `sample-adrs/ADR-0001-payment-status-caching.md` | Demo ADR with a weak security section and thin NFRs |
| `RestAdoWorkItemClient` | `TODO(real-integration)`: read-only Azure DevOps REST. The class throws and does not call out |
| `RestGitLabClient` | `TODO(real-integration)`: sandbox GitLab token, draft MR only, never merge. The class throws and does not call out |
| `DemoActorResolver` | `TODO(real-integration)`: replace `X-Archfactory-Actor` with OIDC/SSO. The header is not authentication |
| `AdrEmbedding` and `V1__init.sql` | `TODO(real-integration)`: fill `vector(768)` from a **local** embedding model later. The column is null today |
| `application.yml` | The PAT and GitLab token keys are empty env vars, marked `TODO(real-integration)` |

`SimulatedGitLabClient` returns URLs on `gitlab.example.invalid` that contain `SIMULATED-`. There is no merge method on `GitLabClient`.

### Three-day demo plan

**Day 1 — Generative UI.** Text becomes JSON, then a rendered screen. Show the allow-list (`kpiCard`, `table`, `barChart`, `pieChart`, `filter`, `form`, `textBlock`), a failed spec being retried, the raw JSON beside the screen, a refine, and Approve. The spec stays pending until that click.

**Day 2 — Software factory.** Pick `WI-1042`. Watch fetch → plan → Java stub → ADR draft → simulated draft MR. Open the stub and the draft. Show the fake MR URL. Approve or reject. Point out that the MR is still a draft.

**Day 3 — ADR review, closing the loop.** Send the factory's ADR draft into review, or load `sample-adrs/ADR-0001-payment-status-caching.md` when you want the weak security section and the thin NFRs to be obvious. Show per-item scores. Approve or reject. Open the audit log and show hashes instead of prompt text.

### Ten-minute demo script

| Time | Do this | Say this |
| --- | --- | --- |
| 0:00 | Home page | ArchFactory drafts architecture artifacts on a local model. A person decides. We do not merge and we do not deploy. |
| 0:40 | Generative UI, use the demo sentence, Generate | The model returns JSON. We validate it against a schema and reject HTML, scripts, and URLs. The screen is a registry of known components bound to sample figures. |
| 2:30 | Refine with "Add a pie chart of decision status", then Approve | Versions are kept. Approve is a separate call. The model cannot finalize the spec. |
| 4:00 | Factory, `WI-1042`, Start | This work item is synthetic. Azure DevOps is mocked. |
| 5:30 | Steps, code stub, ADR draft, MR URL | The URL says SIMULATED. The client has no merge operation. |
| 7:00 | Send ADR draft to review, or Load sample ADR and Score | The sample defers security and says the endpoint "should be fast". The checklist tells the model to score that low. The checklist file is a placeholder for the official one. |
| 8:30 | Approve or reject the review | Name the reviewer. That name is the actor on the approval audit row. |
| 9:10 | Audit page | Time, actor, action, module, target, model, two SHA-256 hashes, status. The database trigger rejects update and delete. |
| 9:40 | Stop | Same loop as the three-day plan: idea, draft, review, human decision. |

`llama3.1:8b` is not deterministic. If a generated ADR happens to invent a strong security section, score the sample ADR so the gap is visible.

### Tests

```bash
cd backend && mvn verify
cd frontend && npm run build
```

Backend tests use a fake AI gateway. They do not start Ollama or Postgres. `mvn verify` is the check that must pass in CI.

### API (short)

| Method | Path | Notes |
| --- | --- | --- |
| POST | `/api/reviews` | ADR markdown in, scores out, status `PENDING_APPROVAL` |
| GET | `/api/reviews`, `/api/reviews/{id}` | |
| GET | `/api/samples/adr` | The day-3 sample |
| POST | `/api/genui/specs` | Description in, spec out |
| POST | `/api/genui/specs/{id}/refine` | New version |
| GET | `/api/genui/specs/{id}/versions` | |
| POST | `/api/factory/runs` | `{ "workItemId": "WI-1042" }`, returns 202 while steps run |
| POST | `/api/factory/runs/automated` | Same body, optional `modelId` (`auto` or a provider id). Stops at `PENDING_APPROVAL` |
| POST | `/api/factory/webhooks/work-item` | Flag off by default. 404 until `ARCHFACTORY_WEBHOOKS_ENABLED=true` |
| GET | `/api/factory/runs/{id}` | Poll until status is not `RUNNING` |
| POST | `/api/factory/runs/{id}/submit-review` | Sends the ADR draft through feature 1 |
| GET | `/api/factory/work-items` | Mocked work items |
| POST | `/api/benchmarks` | `{ "task": "ADR_REVIEW", "modelIds": ["a", "b"], "dryRun": true }` |
| GET | `/api/benchmarks`, `/api/benchmarks/{id}`, `/api/benchmarks/trend`, `/api/benchmarks/board` | Comparison, ArchFactory trend, router snapshot |
| GET | `/api/ai/providers`, `/api/ai/routing` | Configured models and the current recommendation. No API keys |
| POST | `/mcp` | Read-only MCP. 404 until `ARCHFACTORY_MCP_ENABLED=true` |
| POST | `/api/approvals/{type}/{id}` | `type` is `REVIEW`, `GENUI_SPEC`, or `FACTORY_RUN`. Body: `decision` `APPROVE` or `REJECT`, `reviewerName`, `comment` |
| GET | `/api/audit` | Optional `module` filter |

Send `X-Archfactory-Actor` if you want the audit actor to differ from `demo.architect`. Approval still requires `reviewerName` in the body.

---

## العربية

### ما هو ArchFactory

ArchFactory مصنع برمجيات يبني المعمارية ويراجعها، وهو عرض محلي لفريق المعمارية والبحث والتطوير في شركة تقنية مالية.

يكتب المهندس وصف شاشة، أو يختار عنصر عمل، أو يلصق سجل قرار معماري (ADR). النموذج المحلي عبر Ollama يكتب المسودة. الإنسان يوافق أو يرفض. لا يوجد دمج لطلب الدمج، ولا يوجد نشر.

هذا المستودع نسخة أولية. قائمة المراجعة، وقالب سجل القرار، وAzure DevOps، وGitLab كلها عناصر مؤقتة. ابحث في المستودع عن `TODO(real-integration)` و`TEMPORARY PLACEHOLDER` قبل أي استخدام حقيقي.

المشروع يستهدف **Java 17**. **Java 21 يعمل أيضًا** (الرمز المترجم بإصدار 17).

### نظرة على المعمارية

```mermaid
flowchart LR
  User[المهندس] --> UI[واجهة Angular]
  UI --> API[تطبيق Spring Boot واحد مقسّم إلى وحدات]
  API --> AI[بوابة الذكاء]
  AI --> Ollama[Ollama llama3.1 محلي]
  API --> PG[(PostgreSQL مع pgvector)]
  API --> ADO[عميل Azure DevOps وهمي]
  API --> GL[عميل GitLab محاكى]
  API --> Audit[سجل تدقيق للإضافة فقط]
```

| الوحدة | الحزمة | الدور |
| --- | --- | --- |
| بوابة الذكاء | `com.archfactory.ai` | المكان الوحيد الذي يخاطب النموذج، عبر Spring AI وOllama |
| المراجعة | `com.archfactory.review` | درجات قائمة المراجعة لسجل القرار |
| الواجهة التوليدية | `com.archfactory.genui` | مواصفة JSON والتحقق منها والإصدارات |
| المصنع | `com.archfactory.factory` | الخطة، وهيكل الكود، ومسودة السجل، وطلب الدمج |
| الاعتماد | `com.archfactory.approval` | موافقة الإنسان أو رفضه |
| التدقيق | `com.archfactory.audit` | إدخال وقراءة فقط |
| Azure DevOps | `com.archfactory.integration.ado` | عميل وهمي، وكعب REST لا يتصل بالخارج |
| GitLab | `com.archfactory.integration.gitlab` | طلب دمج وهمي، وكعب REST لا يتصل بالخارج |

التفاصيل في [docs/architecture/overview.md](docs/architecture/overview.md). قرارات النسخة الأولية:

- [docs/adr/0001-modular-monolith.md](docs/adr/0001-modular-monolith.md)
- [docs/adr/0002-local-only-ai.md](docs/adr/0002-local-only-ai.md)
- [docs/adr/0003-append-only-audit.md](docs/adr/0003-append-only-audit.md)

### المتطلبات

- Java 17 أو 21، وMaven 3.9 أو أحدث
- Node.js 22 ‏(Angular 22)
- Docker مع Compose
- ذاكرة فارغة تقارب 8 غيغابايت لتشغيل `llama3.1:8b`، ومساحة قرص لوزن النموذج

لا حاجة إلى مفتاح واجهة برمجة. لا توجّه بوابة الذكاء إلى مزود خارجي.

### الإعداد

من جذر المستودع:

```bash
cp .env.example .env
docker compose up -d
docker compose logs -f ollama-pull
```

يشغّل `docker compose up -d` قاعدة PostgreSQL مع pgvector، وخدمة Ollama، وخدمة `ollama-pull` التي تسحب `llama3.1:8b` (أو القيمة في `ARCHFACTORY_AI_MODEL`). انتظر حتى تظهر العبارة `Model ready`. يمكن إعادة السحب يدويًا:

```bash
docker compose exec ollama ollama pull llama3.1:8b
```

الخلفية على المنفذ 8080:

```bash
cd backend
mvn spring-boot:run
```

الواجهة على المنفذ 4200، وتوجّه `/api` إلى الخلفية:

```bash
cd frontend
npm install
npm start
```

افتح http://localhost:4200.

لتشغيل الخلفية والواجهة داخل الحاويات أيضًا (الواجهة على المنفذ 8088):

```bash
docker compose --profile app up --build
```

مسار العرض المعتاد: Compose لقاعدة البيانات وOllama، ثم Maven و`npm start` للتطبيق.

### التكوين

| المتغير | الافتراضي | الغرض |
| --- | --- | --- |
| `ARCHFACTORY_AI_MODEL` | `llama3.1:8b` | اسم نموذج Ollama. يقابله أيضًا `spring.ai.ollama.chat.options.model` في `application.yml` |
| `OLLAMA_BASE_URL` | `http://localhost:11434` | عنوان Ollama المحلي. داخل Compose تستخدم الخلفية `http://ollama:11434` |
| `DATABASE_URL` | `jdbc:postgresql://localhost:5432/archfactory` | قاعدة البيانات |
| `POSTGRES_USER` / `POSTGRES_PASSWORD` / `POSTGRES_DB` | `archfactory` | قاعدة العرض المحلي فقط، وليست سرًا إنتاجيًا |
| `ARCHFACTORY_DEMO_USER` | `demo.architect` | اسم الفاعل إذا غاب الترويسة `X-Archfactory-Actor` |
| `ARCHFACTORY_ADO_MODE` | `mock` | القيمة `rest` تختار الكعب الذي لا يتصل |
| `AZURE_DEVOPS_ORG` / `AZURE_DEVOPS_PROJECT` / `AZURE_DEVOPS_PAT` | فارغ | رمز قراءة فقط، بعد تنفيذ الكعب |
| `ARCHFACTORY_GITLAB_MODE` | `simulated` | القيمة `rest` تختار الكعب الذي لا يتصل |
| `GITLAB_BASE_URL` / `GITLAB_PROJECT_ID` / `GITLAB_TOKEN` | فارغ | رمز لمستودع تجريبي بلا صلاحية دمج، بعد تنفيذ الكعب |
| `ARCHFACTORY_AI_ROUTING_MODE` | `default` | القيمة `auto` تختار أفضل نموذج معتمد من سجل المقارنة. بلا تاريخ يرجع إلى النموذج المحلي |
| `ARCHFACTORY_ALLOW_EXTERNAL_PROVIDERS` | `false` | المزود الخارجي يحتاج أيضًا `approved=true`. النداء المرفوض يُدقَّق ولا يُرسَل النص |
| `ARCHFACTORY_WEBHOOKS_ENABLED` | `false` | `POST /api/factory/webhooks/work-item`. الإطفاء يعيد 404 |
| `ARCHFACTORY_WEBHOOK_SECRET` | فارغ | سر مشترك مؤقت. `TODO(real-integration)`: توقيع HMAC. السر الفارغ لا يعني السماح |
| `ARCHFACTORY_MCP_ENABLED` | `false` | MCP للقراءة فقط على `POST /mcp`. الإطفاء يعيد 404 |

انسخ [`.env.example`](.env.example). لا ترفع ملف `.env` معبأً.

### المصنع الآلي والمقارنة وCursor MCP

زر المصنع اليدوي لم يتغير. زر **Run full automated pipeline** يستدعي `POST /api/factory/runs/automated` ومن غير نقرات إضافية يحمّل عنصر العمل، ويكتب الخطة وهيكل Java ومسودة السجل، ويحسب درجة السجل، ويسجّل الكمون والرموز، ويفتح طلب دمج محاكى، ويتوقف عند `PENDING_APPROVAL`.

`POST /api/factory/webhooks/work-item` يشغّل الحلقة نفسها فقط إذا كان `ARCHFACTORY_WEBHOOKS_ENABLED=true` وطابق السر المشترك. المعالج معلّم بـ `TODO(real-integration)` للتحقق الحقيقي بتوقيع HMAC.

بوابة الذكاء تبقى المسار الوحيد إلى أي نموذج. `RoutingAiGateway` يختار بين نماذج Ollama المحلية. مزود `compatible-http` (مثل Grok أو OpenAI أو LiteLLM) لا يُستدعى إلا إذا كان `ARCHFACTORY_ALLOW_EXTERNAL_PROVIDERS=true` و`approved=true` لذلك المزود. غير ذلك يُرفض النداء بالإجراء `AI_PROVIDER_BLOCKED` قبل فتح أي اتصال.

شاشة Benchmark تقارن نموذجين أو أكثر في الكمون والرموز ودرجة السجل ونسبة سلامة المخطط. التشغيل الجاف حتمي ولا يستدعي نموذجًا. كل سجل قرار ينتجه المصنع يُسجَّل أيضًا بالموضوع `ArchFactory`، والشاشة تعرض الدرجة عبر الزمن. وضع التوجيه `auto` يقرأ هذه الدرجات ونسبة النجاح ويختار أفضل نموذج معتمد حاليًا، ويرجع إلى Ollama المحلي إذا لم يوجد تاريخ. `GET /api/ai/routing` يعرض الاختيار والتفسير. القرار يُضاف إلى `audit_event` بصمات لا نص الطلب.

الواجهة التوليدية تستطيع رسم المقارنة نفسها بالقائمة المسموحة (`kpiCard` و`table` و`barChart` و`pieChart`).

يستطيع Cursor استخدام ArchFactory كخادم MCP للقراءة فقط عندما يكون العلم مضاءً والواجهة على الاسترجاع المحلي. أضف هذا إلى `.cursor/mcp.json` في المشروع المفتوح (لا ترفع سرًا):

```json
{
  "mcpServers": {
    "archfactory": {
      "url": "http://127.0.0.1:8080/mcp"
    }
  }
}
```

الأدوات: `get_adr_checklist` و`score_adr_readonly` و`list_benchmark_results` و`get_self_benchmark_trend` و`get_routing_recommendation`. لا توجد أداة اعتماد أو دمج أو بدء مصنع. `score_adr_readonly` لا تدرج صف `adr_review`. إذا كان Cursor لا يقبل إلا خادم stdio، وجّه وكيلًا محليًا من stdio إلى HTTP نحو العنوان نفسه. الخادم يرفض الكتابة في الحالتين.

### العناصر المؤقتة ومواضع TODO

| المكان | ماذا يُستبدل |
| --- | --- |
| `backend/src/main/resources/checklists/default-adr-checklist.json` | الحقل `_note` يقول **TEMPORARY PLACEHOLDER**. ضع قائمة المراجعة الرسمية للفريق |
| `templates/adr-template.md` | **TEMPORARY PLACEHOLDER** لقالب سجل القرار الرسمي |
| `sample-data/ado/work-items.json` | عناصر عمل وهمية لشركة Harbor Pay الخيالية |
| `sample-adrs/ADR-0001-payment-status-caching.md` | سجل قرار للعرض، قسم الأمان ضعيف ومتطلبات الأداء غير مقاسة |
| `RestAdoWorkItemClient` | `TODO(real-integration)`: عميل REST للقراءة فقط. الصنف يرمي استثناءً ولا يتصل |
| `RestGitLabClient` | `TODO(real-integration)`: رمز لمستودع تجريبي، طلب دمج مسودة فقط، بلا دمج. الصنف يرمي استثناءً ولا يتصل |
| `DemoActorResolver` | `TODO(real-integration)`: استبدال `X-Archfactory-Actor` بـ OIDC/SSO. الترويسة ليست مصادقة |
| `AdrEmbedding` و`V1__init.sql` | `TODO(real-integration)`: ملء عمود `vector(768)` من نموذج تضمين **محلي** لاحقًا. العمود فارغ الآن |
| `application.yml` | مفاتيح الرمز السري فارغة وتعلوها `TODO(real-integration)` |

`SimulatedGitLabClient` يعيد عناوين على `gitlab.example.invalid` تحتوي `SIMULATED-`. لا توجد عملية دمج في `GitLabClient`.

### خطة العرض لثلاثة أيام

**اليوم 1 — الواجهة التوليدية.** النص يصبح JSON ثم شاشة. أظهر الأنواع المسموحة (`kpiCard` و`table` و`barChart` و`pieChart` و`filter` و`form` و`textBlock`)، وإعادة المحاولة عند فشل التحقق، وJSON بجانب الشاشة، ثم التحسين، ثم زر الموافقة. تبقى المواصفة قيد الموافقة حتى هذا النقر.

**اليوم 2 — مصنع البرمجيات.** اختر `WI-1042`. راقب الجلب ثم الخطة ثم هيكل Java ثم مسودة سجل القرار ثم طلب الدمج المحاكى. افتح الهيكل والمسودة. أظهر عنوان الطلب الوهمي. وافق أو ارفض. نبّه إلى أن الطلب بقي مسودة.

**اليوم 3 — مراجعة سجل القرار وإغلاق الحلقة.** أرسل مسودة المصنع إلى المراجعة، أو حمّل `sample-adrs/ADR-0001-payment-status-caching.md` إذا أردت إظهار ضعف الأمان وغياب الأرقام في المتطلبات غير الوظيفية. أظهر الدرجة لكل بند. وافق أو ارفض. افتح سجل التدقيق وأظهر البصمات بدل نص الطلب.

### نص العرض في عشر دقائق

| الوقت | ماذا تفعل | ماذا تقول |
| --- | --- | --- |
| 0:00 | الصفحة الرئيسية | ArchFactory يكتب مسودات المعمارية بنموذج محلي. الإنسان يقرر. لا ندمج ولا ننشر. |
| 0:40 | الواجهة التوليدية، جملة العرض، ثم توليد | النموذج يعيد JSON. نتحقق منه مقابل مخطط ونرفض HTML والسكريبت والعناوين. الشاشة سجل مكوّنات معروفة مربوط ببيانات نموذجية. |
| 2:30 | حسّن بعبارة «أضف مخططًا دائريًا لحالة القرار»، ثم وافق | الإصدارات تُحفظ. الموافقة نداء مستقل. النموذج لا يستطيع اعتماد المواصفة. |
| 4:00 | المصنع، `WI-1042`، ابدأ | عنصر العمل اصطناعي. Azure DevOps محاكى. |
| 5:30 | الخطوات، هيكل الكود، مسودة السجل، عنوان الطلب | العنوان يقول SIMULATED. العميل بلا عملية دمج. |
| 7:00 | أرسل المسودة للمراجعة، أو حمّل السجل النموذجي ثم احسب الدرجة | النموذج النموذجي يؤجل الأمان ويقول إن المسار «يجب أن يكون سريعًا». القائمة تطلب درجة منخفضة لذلك. ملف القائمة عنصر مؤقت. |
| 8:30 | وافق أو ارفض المراجعة | اكتب اسم المراجع. هذا الاسم هو الفاعل في صف اعتماد التدقيق. |
| 9:10 | صفحة التدقيق | الوقت، الفاعل، الإجراء، الوحدة، الهدف، النموذج، بصمتا SHA-256، الحالة. مشغّل قاعدة البيانات يرفض التعديل والحذف. |
| 9:40 | اختم | الحلقة نفسها لخطة الأيام الثلاثة: فكرة، مسودة، مراجعة، قرار إنسان. |

النموذج `llama3.1:8b` غير حتمي. إذا كتبت مسودة المصنع قسم أمان قويًا بالصدفة، راجع سجل القرار النموذجي حتى يظهر النقص.

### الاختبارات

```bash
cd backend && mvn verify
cd frontend && npm run build
```

اختبارات الخلفية تستخدم بوابة ذكاء وهمية. لا تشغّل Ollama ولا Postgres. `mvn verify` هو الفحص المطلوب.

### الواجهة البرمجية باختصار

| الطريقة | المسار | ملاحظة |
| --- | --- | --- |
| POST | `/api/reviews` | نص السجل يدخل، والدرجات تخرج، والحالة `PENDING_APPROVAL` |
| GET | `/api/reviews` و`/api/reviews/{id}` | |
| GET | `/api/samples/adr` | نموذج اليوم الثالث |
| POST | `/api/genui/specs` | الوصف يدخل والمواصفة تخرج |
| POST | `/api/genui/specs/{id}/refine` | إصدار جديد |
| GET | `/api/genui/specs/{id}/versions` | |
| POST | `/api/factory/runs` | الجسم `{ "workItemId": "WI-1042" }`، والاستجابة 202 أثناء الخطوات |
| POST | `/api/factory/runs/automated` | الجسم نفسه، و`modelId` اختياري (`auto` أو معرّف مزود). يتوقف عند `PENDING_APPROVAL` |
| POST | `/api/factory/webhooks/work-item` | مطفأ افتراضيًا. 404 حتى `ARCHFACTORY_WEBHOOKS_ENABLED=true` |
| GET | `/api/factory/runs/{id}` | كرر الطلب حتى تخرج الحالة من `RUNNING` |
| POST | `/api/factory/runs/{id}/submit-review` | يرسل مسودة السجل إلى المراجعة |
| GET | `/api/factory/work-items` | عناصر العمل الوهمية |
| POST | `/api/benchmarks` | `{ "task": "ADR_REVIEW", "modelIds": ["a", "b"], "dryRun": true }` |
| GET | `/api/benchmarks` و`/api/benchmarks/{id}` و`/api/benchmarks/trend` و`/api/benchmarks/board` | المقارنة، واتجاه ArchFactory، ولقطة الموجّه |
| GET | `/api/ai/providers` و`/api/ai/routing` | النماذج المضبوطة والتوصية الحالية. بلا مفاتيح |
| POST | `/mcp` | MCP للقراءة فقط. 404 حتى `ARCHFACTORY_MCP_ENABLED=true` |
| POST | `/api/approvals/{type}/{id}` | النوع `REVIEW` أو `GENUI_SPEC` أو `FACTORY_RUN`. الجسم: `decision` بقيمة `APPROVE` أو `REJECT`، و`reviewerName`، و`comment` |
| GET | `/api/audit` | تصفية اختيارية بـ `module` |

أرسل `X-Archfactory-Actor` إذا أردت فاعلًا غير `demo.architect` في التدقيق. الاعتماد ما زال يطلب `reviewerName` في الجسم.
