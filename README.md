# InvoiceGuard: AI-Assisted Invoice Verification System — Rathlavath Shivaraj

## The problem, in my words

City council accounts teams process hundreds of supplier invoices every week, often received as PDFs or scanned documents. Manually entering invoice information is time-consuming and creates opportunities for data-entry errors, incorrect totals, and duplicate payments.

I built **InvoiceGuard**, an AI-assisted invoice verification system that extracts information from uploaded invoices, validates financial calculations, identifies potential duplicates, and helps accounts clerks decide which invoices require further review.

The goal is not to replace human approval with AI. Instead, the system combines AI-powered extraction with deterministic backend validation and human decision-making to make invoice processing more reliable and traceable.

---

## Live Demo & Video Demonstration

- **Live Application:** [https://invoiceguard-1zfh.onrender.com/](https://invoiceguard-1zfh.onrender.com/) *(Render free-tier instances may take 30–60s to wake from idle)*
- **Video Demonstration:** [Watch the InvoiceGuard Demo Video (Google Drive)](https://drive.google.com/file/d/1aUoGnsBkx8RF3ql8P9gjNB7Zr-JUwUWp/view?usp=sharing)
- **GitHub Repository:** [https://github.com/shivarajrathod08/invoiceguard-ap-verification](https://github.com/shivarajrathod08/invoiceguard-ap-verification)

---

## Questions I asked (and the answers), and questions I'd still ask

Since direct access to the city council accounts team was not available, I documented the questions I would ask stakeholders and the assumptions used for the MVP in [`QUESTIONS_AND_ASSUMPTIONS.md`](./QUESTIONS_AND_ASSUMPTIONS.md).

### Questions I'd ask the accounts team

1. Which invoice formats and languages does the council receive?
2. Approximately how many invoices are processed each week?
3. Is there an approved supplier database against which vendor details can be verified?
4. Are invoice numbers unique for each supplier?
5. Are purchase order numbers mandatory?
6. Which tax rules, currencies, and rounding conventions must be supported?
7. How should the system handle credit notes and revised invoices?
8. What should happen when a potential duplicate is detected?
9. Who is authorized to verify or reject an invoice?
10. Are multiple approval levels required?
11. How long must invoices and audit records be retained?
12. Are there specific privacy, security, or regulatory requirements?
13. Does the council use an existing accounting or payment system?

### Answers and information available

The challenge establishes that invoices arrive as PDFs or scanned documents, manual entry creates errors, and duplicate payments are a concern. It does not specify the council's supplier database, approval policies, tax configuration, or existing accounting software.

These details would need stakeholder confirmation before a production rollout.

---

## Assumptions I made

For the MVP, I made the following assumptions:

- Invoices are uploaded in PDF, JPG, JPEG, or PNG format (up to 15 MB).
- Each invoice should contain identifiable vendor, invoice number, date, line items, and total information where available.
- Gemini is used to extract information, but extracted values are not automatically trusted.
- Financial calculations are independently checked by deterministic Java `BigDecimal` (`RoundingMode.HALF_UP`) validation logic (`±$0.02` per-line and `±$0.05` total rounding tolerance; tax-inclusive totals flagged as `WARNING` rather than hard `FAIL`).
- Vendor name and invoice number are the primary identifiers for duplicate detection (normalized deterministically for punctuation, case, separators, and common trailing legal suffixes such as `Ltd`, `Inc`, `Corp`, `LLC`).
- Similar vendor, amount, and date combinations are treated as `POTENTIAL` duplicates for human review rather than automatically confirmed duplicates.
- Missing or unreadable information requires human review.
- A clerk must explicitly verify or reject an invoice (with an explicit reviewer identity and mandatory non-blank audit comment when rejecting or verifying items with `FAIL` rules or any duplicate flag: `EXACT_FILE`, `EXACT_IDENTITY`, or `POTENTIAL`).
- Verification (`VERIFIED`) approves for downstream AP processing only and **never** authorizes or executes payment.
- Uploaded files are hashed (SHA-256) and held transiently in memory (`TEMPORARY_IN_MEMORY`, bounded 25-item preview cache) without claiming permanent file retention on ephemeral container storage, while structured invoice records, line items, validation results, and audit history are persisted in PostgreSQL.
- Synthetic invoices ([`samples/`](./samples/)) are used for development and testing.

These assumptions should be revisited with the council before production use. See [`QUESTIONS_AND_ASSUMPTIONS.md`](./QUESTIONS_AND_ASSUMPTIONS.md) for the complete 16-question analysis.

---

## What I built and how to run it

### Features

- Invoice upload (`PDF`, `PNG`, `JPG`, `JPEG`) with extension, binary magic-byte, ImageIO, and PDFBox validation (rejecting encrypted PDFs and malformed files).
- Asynchronous extraction pipeline (`UPLOADED` → `PROCESSING` → `READY_FOR_REVIEW` / `NEEDS_REVIEW` / `FAILED` → `VERIFIED` / `REJECTED`).
- AI-powered structured extraction of vendor details, invoice number (verbatim), dates, currency, PO number, line items, taxes, discounts, totals, evidence snippets, and readability notes.
- Deterministic backend financial validation engine (`VND-001`, `VND-002`, `INV-001`, `DAT-001`, `DAT-002`, `CUR-001`, `FIN-001`, `FIN-002`, `FIN-003`, `FIN-004`, `EXT-001`).
- 3-layer duplicate detection:
  1. `EXACT_FILE` (SHA-256 checksum)
  2. `EXACT_IDENTITY` (normalized vendor + invoice #, backed by PostgreSQL `pg_advisory_xact_lock` and partial unique indexes `uq_canonical_file_sha256` / `uq_canonical_vendor_invoice`)
  3. `POTENTIAL` (same vendor + matching grand total/date)
- Human review and correction workspace with split-screen invoice preview, editable fields/line items, re-validation, and explicit verify/reject actions.
- Append-only audit history (`audit_events`) with field-level `old` → `new` diffs and CSV export.
- Executive monitoring dashboard and OpenAPI/Swagger documentation (`/swagger-ui.html`).

### Technology stack

| Component | Technology |
|---|---|
| Backend | Java 21, Spring Boot 3.5.16, Apache PDFBox 3.0.4, SpringDoc OpenAPI |
| Frontend | React 19, TypeScript, Vite 6, Tailwind CSS v4 |
| Database | PostgreSQL (tested on PostgreSQL 18.6) |
| AI extraction | Google Gemini API (`gemini-3.5-flash-lite` structured JSON schema) |
| Database migrations | Flyway (`V1__init_schema.sql`) |
| Build tool | Maven Wrapper (`./mvnw` / `mvnw.cmd`) |
| Deployment | Docker multi-stage build + Render (`render.yaml`) |
| UI/UX design | Google Stitch MCP |

### Architecture

Clean modular monolith under [`backend/src/main/java/com/invoiceguard/`](./backend/src/main/java/com/invoiceguard/):

- `config` — Render `DATABASE_URL` / `DATABASE_USERNAME` / `DATABASE_PASSWORD` adapter, CORS, OpenAPI, global exception handling
- `invoice` — JPA entities, repositories, upload/list/detail/preview REST APIs, bounded in-memory preview store
- `extraction` — Binary file validation, Gemini REST client, structured JSON parser, async workflow orchestration
- `validation` — Deterministic `BigDecimal` `FinancialValidationEngine`
- `duplicate` — `NormalizationUtils` & 3-layer `DuplicateDetectionService`
- `review` — Clerk edits with diff auditing, re-validation, and explicit `VERIFY` / `REJECT` state transitions
- `audit` — Immutable audit trail service & search/export APIs
- `dashboard` — KPI summary, 7-status distribution, priority review queue
- `configuration` — `/api/health` and non-secret `/api/system/info`

### Local setup

**Prerequisites**

- Java 21+
- Node.js 20+ and npm
- PostgreSQL 14+ (with database `invoiceguard` created)
- Gemini API key

**1. Clone the repository**

```bash
git clone https://github.com/shivarajrathod08/invoiceguard-ap-verification.git
cd invoiceguard-ap-verification
```

**2. Configure environment variables**

Create your local environment configuration using [`.env.example`](./.env.example) as a reference (never commit `.env` or secrets):

```env
SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5432/invoiceguard
SPRING_DATASOURCE_USERNAME=postgres
SPRING_DATASOURCE_PASSWORD=postgres
GEMINI_API_KEY=<YOUR_GEMINI_API_KEY>
```

*(Also supports `DATABASE_URL`, `DATABASE_USERNAME`, and `DATABASE_PASSWORD`.)*

**3. Start the backend**

```bash
cd backend
./mvnw test
./mvnw spring-boot:run
```

*(On Windows PowerShell, use `.\mvnw.cmd test` and `.\mvnw.cmd spring-boot:run`.)*

**4. Start the frontend**

```bash
cd frontend
npm install
npm run dev
```

**5. Open the application**

```text
http://localhost:5173
```

API documentation (when backend is running): `http://localhost:8080/swagger-ui.html`

### API Endpoints

- `POST /api/invoices/upload` — Upload PDF/PNG/JPG (`sync=true` optional)
- `GET /api/invoices` — Paginated search, status, date range, and sorting
- `GET /api/invoices/{id}` — Full invoice details, validation rules, and duplicate alert
- `GET /api/invoices/{id}/preview` — Transient in-memory document preview
- `POST /api/invoices/{id}/retry-extraction` — Retry failed extraction
- `PUT /api/invoices/{id}` — Save clerk edits and re-run validation & duplicate checks
- `POST /api/invoices/{id}/review` — Record `VERIFY` or `REJECT` decision
- `GET /api/invoices/{id}/audit` & `GET /api/audit` — Audit trail endpoints
- `GET /api/dashboard/summary` — Dashboard KPIs and priority queue
- `GET /api/health` & `GET /api/system/info` — Health and non-secret runtime metadata

### Render Deployment Guide

[`Dockerfile`](./Dockerfile) builds the React frontend and embeds `dist/` into the Spring Boot JAR (`src/main/resources/static/`), serving both frontend and `/api/**` from a single Render Web Service alongside Render PostgreSQL via [`render.yaml`](./render.yaml).

1. Push this repository to GitHub.
2. In Render Dashboard, select **New + → Blueprint** and connect the repository (`render.yaml` provisions `invoiceguard-db` and `invoiceguard-app`).
3. Set `GEMINI_API_KEY` when prompted.
4. Render injects `DATABASE_URL`, builds the Docker container, executes Flyway `V1__init_schema.sql`, and checks `/api/health`.

**Free-tier limitations:** Render Free web services spin down after 15 minutes of idle (~30–60s cold start), and Render Free PostgreSQL databases expire 30 days after creation unless upgraded to a paid plan.

### Live deployment

**Render application:** [https://invoiceguard-1zfh.onrender.com/](https://invoiceguard-1zfh.onrender.com/)

**API health check:** <YOUR_RENDER_HEALTH_CHECK_URL> *(endpoint path `/api/health` is configured in [`render.yaml`](./render.yaml); public health-check URL not separately verified in this documentation check)*

> Deployed on Render using [`Dockerfile`](./Dockerfile) and [`render.yaml`](./render.yaml). Automated tests and local manual end-to-end verification results are detailed below and in [`VERIFICATION_LOG.md`](./VERIFICATION_LOG.md).

---

## How I checked it works

### 1. Automated tests & production build

- **Backend tests (`./mvnw.cmd test` / `./mvnw.cmd test package`):** **25/25 tests passed** (`0` failures, `0` errors, `0` skipped) against PostgreSQL 18.6 (`InvoiceGuardIntegrationTest` uses `@MockitoBean GeminiExtractionClient` for deterministic offline execution; `GeminiExtractionClientTest` verifies the `gemini-3.5-flash-lite` HTTP/JSON contract against an embedded `HttpServer`).
- **Frontend production build (`npm run build`):** `tsc -b && vite build` completed cleanly with zero TypeScript or bundling errors.

### 2. Manual end-to-end verification (live Gemini `gemini-3.5-flash-lite` + PostgreSQL)

Live extraction via `gemini-3.5-flash-lite` was tested end-to-end locally with synthetic documents and PostgreSQL 18.6:

| Scenario | Verified behavior |
|---|---|
| **Non-invoice PDF (academic report)** | Gemini did not hallucinate missing invoice identifiers; missing required fields were detected and flagged for human review. |
| **Synthetic sample invoice PDF** | Live Gemini extraction populated vendor, invoice number, dates, line items, and totals; deterministic engine passed **11/11 financial validation rules** (`0` warnings, `0` failures). |
| **Manual field correction & re-validation** | Editing a header/line-item field persisted changes to PostgreSQL, recorded the exact changed-field count and diff in `FIELD_CORRECTED`, skipped false `FIELD_CORRECTED` events on unchanged saves, and re-ran deterministic validation. |
| **Verification (`VERIFIED` ≠ `PAID`)** | Clerk verified the reviewed invoice for downstream AP processing; confirmed verification never executes or authorizes payment. |
| **Exact-file duplicate (`EXACT_FILE`)** | Re-uploading identical bytes triggered SHA-256 duplicate detection and logged `DUPLICATE_DETECTED`. |
| **Cross-file identity duplicate (`EXACT_IDENTITY`)** | Uploading a different PDF with the same normalized vendor and invoice number triggered Layer 2 identity-based duplicate detection and logged `DUPLICATE_DETECTED`. |
| **Duplicate guardrail & rejection** | Backend blocked verification of flagged duplicates unless an explicit reviewer identity and non-blank override reason were supplied; duplicate rejection (`REJECTED`) required and recorded a mandatory audit reason. |
| **Edge-case synthetic suite (`samples/`)** | Verified poor-quality scan warnings, incorrect grand total (`FIN-003 FAIL`), missing fields (`VND-001`/`INV-001 FAIL`), `POTENTIAL` duplicates, unsupported `.txt` (`400`), encrypted PDF rejection (`400`), and 2-thread concurrent uploads. |

Full automated and manual verification details—including untested areas—are documented in [`VERIFICATION_LOG.md`](./VERIFICATION_LOG.md).

---

## How I used AI tools

AI tools were used to support development and document processing (detailed in [`AI_USAGE.md`](./AI_USAGE.md)):

- **Google Antigravity:** Assisted with implementation planning, code generation, debugging, and development workflows.
- **Google Stitch MCP:** Generated the `InvoiceGuard` design system and all 7 UI screens used as the frontend source of truth.
- **Google Gemini API:** Used server-side (`gemini-3.5-flash-lite`) for structured JSON extraction from invoice PDFs and images.

AI-generated extraction results are treated as untrusted input. Backend validation independently checks financial calculations and business rules in `BigDecimal`. Human review remains necessary for incomplete, inconsistent, or potentially duplicate invoices.

---

## Known Limitations

- **No Enterprise Auth/RBAC:** The MVP records an editable clerk identity (`M. Vance` default) for audit attribution rather than enforcing SSO/RBAC login; do not expose as an unauthenticated production AP system.
- **Transient File Preview Only:** Uploaded files are hashed and held in an in-memory LRU cache (`TEMPORARY_IN_MEMORY`, 25-file cap) and are not persisted across container restarts (invoice metadata, line items, validation results, and audit history persist in PostgreSQL).
- **Vendor Master & Normalization:** Suffix/punctuation/Unicode normalization catches formatting differences but cannot reconcile unrelated DBA trading names without an external Vendor Master database.
- **Remaining Unverified Edge Cases:** Automated tests verify backend logic against local PostgreSQL 18.6 (`@MockitoBean GeminiExtractionClient` in integration tests) and `npm run build` verifies the frontend bundle; explicit >15 MB browser upload stress testing, live DB outage UI simulation, and a separate public `/api/health` endpoint probe were not executed in this verification pass.

---

## What I'd do next with more time

- Integrate an approved supplier master database.
- Add configurable tax rules and support for more complex invoice formats.
- Improve extraction quality for low-resolution and handwritten invoices.
- Add role-based authentication and multi-level approval workflows.
- Introduce secure persistent document storage and retention policies (S3/GCS).
- Integrate with existing accounting and payment systems.
- Add stronger monitoring, operational alerts, and production security controls.
- Evaluate extraction accuracy against a larger, representative invoice dataset.

---

## Demo

- **Video Demonstration:** [Watch the InvoiceGuard Demo Video (Google Drive)](https://drive.google.com/file/d/1aUoGnsBkx8RF3ql8P9gjNB7Zr-JUwUWp/view?usp=sharing)
- **Live Application:** [https://invoiceguard-1zfh.onrender.com/](https://invoiceguard-1zfh.onrender.com/)
- **Source Repository:** [https://github.com/shivarajrathod08/invoiceguard-ap-verification](https://github.com/shivarajrathod08/invoiceguard-ap-verification)
