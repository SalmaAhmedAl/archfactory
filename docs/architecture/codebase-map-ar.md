# خريطة ArchFactory

هذه الصفحة لسلمة: صورة واحدة للمستودع، ثم مسار الطلب من الشاشة حتى النتيجة، ثم كيف تعرضين النموذج لمديرك في عشر دقائق.

المصطلحات الإنجليزية تبقى كما هي في الكود (`Factory`, `ADR`, `Ollama`, `audit_event`). الشرح بالعربية البسيطة.

## 1. الصورة الكبيرة

المستخدم يفتح Angular على المنفذ 4200. الواجهة تنادي Spring Boot على المنفذ 8080 عبر `/api`. كل نداء لنموذج يمر من AI Gateway فقط. النموذج الافتراضي Ollama محلي (`llama3.1:8b`). Postgres يحفظ المسودات والمراجعات والموافقات. جدول `audit_event` يسجّل بصمة SHA-256 فقط، ولا يحفظ نص الطلب. لا شيء يصبح `APPROVED` إلا من بوابة الإنسان `POST /api/approvals/{type}/{id}`. لا يوجد دمج ولا نشر. Docker Compose يشغّل Postgres مع pgvector، وOllama، ويمكنه تشغيل التطبيق بملف التعريف `app`.

```mermaid
flowchart LR
  User[المهندس] --> UI[Angular]
  UI --> API[Spring Boot]
  API --> Gateway[AI Gateway]
  Gateway --> Ollama[Ollama محلي]
  API --> PG[(Postgres + pgvector)]
  API --> Audit[audit_event إضافة فقط]
  API --> Human[Human Approval Gate]
```

| القطعة | أين | ماذا تفعل |
| --- | --- | --- |
| الواجهة | `frontend/` | شاشات Generative UI وFactory وBenchmark وADR review وAudit |
| الخلفية | `backend/` | تطبيق واحد مقسوم إلى حزم |
| النموذج | خدمة `ollama` في `docker-compose.yml` | النموذج المحلي. لا مفتاح مطلوب للعرض |
| القاعدة | خدمة `postgres` في `docker-compose.yml` | الجداول، وامتداد pgvector جاهز وعمود التضمين ما زال فارغًا |
| التدقيق | `backend/src/main/java/com/archfactory/audit/` | إضافة وقراءة. المشغّل في `V1__init.sql` يرفض التعديل والحذف |
| موافقة الإنسان | `backend/src/main/java/com/archfactory/approval/` | المسار الوحيد إلى `APPROVED` أو `REJECTED` |

## 2. مسار الطلب والحزم

ابدئي من الواجهة ثم انزلي مع الطلب.

1. **الصفحة التي يراها المستخدم.** المسارات في `frontend/src/app/app.routes.ts`. القائمة في `frontend/src/app/app.html`. النداءات في `frontend/src/app/api.service.ts`.
2. **وصف شاشة (Generative UI).** `frontend/src/app/pages/genui.page.ts` يرسل النص إلى `POST /api/genui/specs`. الخدمة `backend/src/main/java/com/archfactory/genui/GenUiService.java` تطلب JSON من البوابة. `UiSpecValidator` يقبل فقط `kpiCard` و`table` و`barChart` و`pieChart` و`filter` و`form` و`textBlock`. الرسم في `frontend/src/app/genui/spec-renderer.ts` و`frontend/src/app/genui/widgets.ts`. المواصفة تبقى `PENDING_APPROVAL`.
3. **عنصر عمل (Factory).** `frontend/src/app/pages/factory.page.ts` يقرأ العناصر الوهمية من `GET /api/factory/work-items`. المصدر `sample-data/ado/work-items.json` عبر `backend/src/main/java/com/archfactory/integration/ado/MockAdoWorkItemClient.java`. الزر اليدوي ينادي `POST /api/factory/runs`. التنفيذ في `backend/src/main/java/com/archfactory/factory/FactoryPipeline.java`: جلب، خطة، هيكل Java، مسودة ADR، ثم طلب دمج محاكى من `SimulatedGitLabClient`. العنوان يحتوي `SIMULATED-` وعلى النطاق `gitlab.example.invalid`. الحالة `PENDING_APPROVAL`.
4. **مراجعة ADR.** `frontend/src/app/pages/review.page.ts` أو زر «Send ADR draft to review». الخدمة `backend/src/main/java/com/archfactory/review/ReviewService.java` تحمّل القائمة من `backend/src/main/resources/checklists/default-adr-checklist.json` (العنصر مؤقت: `TEMPORARY PLACEHOLDER`). البنود: `context` و`alternatives` و`tradeoffs` و`security` و`nfrs`. الدرجة من 0 إلى 5. الصف في جدول `adr_review`.
5. **موافقة الإنسان.** `frontend/src/app/approval.bar.ts` يرسل `POST /api/approvals/REVIEW|GENUI_SPEC|FACTORY_RUN/{id}`. المنطق في `ApprovalService.java`. اعتماد تشغيل المصنع لا يدمج طلب GitLab. الواجهة `GitLabClient` بلا عملية دمج.
6. **التدقيق.** كل نداء نموذج يمر من `AuditingAiGateway`. الصفحة `frontend/src/app/pages/audit.page.ts` تقرأ `GET /api/audit`. الجدول معرّف في `backend/src/main/resources/db/migration/V1__init.sql`.

حزم الخلفية بالاسم الحقيقي:

| الحزمة | المجلد |
| --- | --- |
| `com.archfactory.ai` | `backend/src/main/java/com/archfactory/ai/` |
| `com.archfactory.review` | `backend/src/main/java/com/archfactory/review/` |
| `com.archfactory.genui` | `backend/src/main/java/com/archfactory/genui/` |
| `com.archfactory.factory` | `backend/src/main/java/com/archfactory/factory/` |
| `com.archfactory.benchmark` | `backend/src/main/java/com/archfactory/benchmark/` |
| `com.archfactory.approval` | `backend/src/main/java/com/archfactory/approval/` |
| `com.archfactory.audit` | `backend/src/main/java/com/archfactory/audit/` |
| `com.archfactory.mcp` | `backend/src/main/java/com/archfactory/mcp/` |
| `com.archfactory.integration.ado` | `backend/src/main/java/com/archfactory/integration/ado/` |
| `com.archfactory.integration.gitlab` | `backend/src/main/java/com/archfactory/integration/gitlab/` |

## 3. الميزات، بما فيها إضافات ADEMark

**موجود من النسخة الأولى**

- Generative UI: نص يصبح شاشة من مكوّنات معروفة.
- Factory اليدوي: عنصر عمل يصبح خطة وهيكلًا ومسودة ADR وطلب دمج مسودة.
- ADR review: درجة القائمة. النموذج `sample-adrs/ADR-0001-payment-status-caching.md` ضعيف في الأمان وفي الأرقام.
- Human Approval Gate و`audit_event`.

**1. الخط الآلي.** الزر «Run full automated pipeline» في صفحة Factory، أو `POST /api/factory/runs/automated`. الصف `AutomatedFactoryPipeline.java` يكمّل المراجعة والمقاييس ثم يتوقف عند `PENDING_APPROVAL`. الويب هوك `POST /api/factory/webhooks/work-item` مطفأ بـ `ARCHFACTORY_WEBHOOKS_ENABLED`. التعليق `TODO(real-integration)` في `WebhookGate.java` يعني أن السر المشترك ليس توقيع HMAC بعد.

**2. الموجّه ولوحة المقارنة.** `RoutingAiGateway.java` هو من يختار النموذج. `OllamaAiGateway.java` ما زال الصنف الوحيد الذي يستخدم `ChatClient`. المزود الخارجي صنفه `CompatibleHttpGateway` ونوعه `compatible-http`، وممنوع ما لم يكن `ARCHFACTORY_ALLOW_EXTERNAL_PROVIDERS=true` و`approved=true`. الرفض يُسجَّل `AI_PROVIDER_BLOCKED` قبل أي اتصال. الشاشة `frontend/src/app/pages/benchmark.page.ts`. الواجهة البرمجية في `BenchmarkController.java`. جداول `benchmark_run` و`benchmark_result` في `V2__factory_metrics_and_benchmark.sql`. التشغيل الجاف (`dryRun: true`) لا يحتاج نموذجًا. زر «Render benchmark comparison» في Generative UI يرسم `kpiCard` و`table` و`barChart` و`pieChart` من غير أن يحفظ مواصفة جديدة.

**3. ArchFactory موضوع مقارنة.** عندما ينتج المصنع ADR، `BenchmarkService.record` يضيف صفًا موضوعه `ArchFactory` مع النموذج والكمون والرموز والدرجة إن وُجدت. صفحة Benchmark تعرض «Quality over time».

**4. الموجّه التكيفي.** `ARCHFACTORY_AI_ROUTING_MODE=auto` أو `modelId` بقيمة `auto` في التشغيل الآلي. الموجّه يقرأ درجات `benchmark_result` للنماذج المعتمدة فقط. بلا تاريخ يستخدم `ollama-default`. `GET /api/ai/routing` يعرض الاختيار والتفسير. القرار يُبصم في `audit_event` بالإجراء `AI_ROUTE_SELECTED`. الإنسان ما زال من يعتمد المسودة.

**5. MCP للقراءة فقط.** `McpController.java` على `POST /mcp`. العلم `ARCHFACTORY_MCP_ENABLED` مطفأ فيرجع 404. الأدوات: `get_adr_checklist` و`score_adr_readonly` و`list_benchmark_results` و`get_self_benchmark_trend` و`get_routing_recommendation`. لا أداة اعتماد ولا دمج. مثال Cursor في `README.md` داخل `.cursor/mcp.json`.

## 4. التشغيل وعرض عشر دقائق

من جذر المستودع:

```bash
cp .env.example .env
docker compose up -d
docker compose logs -f ollama-pull
```

انتظري `Model ready`. ثم:

```bash
cd backend && mvn spring-boot:run
```

في طرف آخر:

```bash
cd frontend && npm install && npm start
```

افتحي http://localhost:4200.

| الدقيقة | ماذا تفعلين | ماذا تقولين |
| --- | --- | --- |
| 0:00 | الصفحة الرئيسية | ArchFactory يكتب مسودات معمارية على نموذج محلي. الإنسان يقرر. لا ندمج ولا ننشر. |
| 1:00 | Generative UI، جملة العرض، Generate | JSON يُفحص. المكوّنات من قائمة مغلقة. |
| 2:30 | Factory، `WI-1042`، Start factory run | Azure DevOps محاكى. الخطوات الخمس. عنوان الطلب يقول SIMULATED. |
| 4:30 | Run full automated pipeline | نفس العنصر، لكن المراجعة والدرجة والمقاييس تأتي وحدها، ثم يتوقف الشريط على Approve أو Reject. |
| 6:30 | Benchmark، Dry-run، Run benchmark | جدول ورسوم للنماذج. ArchFactory يظهر في الاتجاه عندما توجد درجة. |
| 8:00 | ADR review، حمّلي `sample-adrs/ADR-0001-payment-status-caching.md` | الأمان «يُعالَج لاحقًا» والجملة «should be fast» تأخذ درجة منخفضة. القائمة ملف مؤقت. |
| 9:00 | Approve أو Reject، ثم Audit | الاسم الذي تكتبينه هو الفاعل. الجدول يعرض بصمات لا نص الطلب. |
| 9:40 | أوقفي | الحلقة: فكرة، مسودة، مراجعة، قرار إنسان. المقارنة والتوجيه لا يلغيان هذا القرار. |

ملف العرض الضعيف: `sample-adrs/ADR-0001-payment-status-caching.md`.

اختبارات من غير Ollama ومن غير Postgres:

```bash
cd backend && mvn verify
cd frontend && npm run build && npm test
```
