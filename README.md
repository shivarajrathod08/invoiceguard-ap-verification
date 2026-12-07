# InvoiceGuard — AI-Assisted Invoice Verification System

> **"The Invoice That Almost Got Paid"** — A municipal accounts payable verification platform that combines Google Gemini multimodal extraction, deterministic `BigDecimal` financial validation, multi-layer duplicate prevention, human-in-the-loop review, and an immutable audit trail.

**Live Deployment URL:** *(Pending Render deployment — see [Deployment Status](#deployment-status) and [Render Deployment Guide](#render-deployment-guide))*

---

## Problem Statement

A city council accounts payable team receives hundreds of supplier invoices each week in PDF and scanned-image formats. Manual retyping introduces data-entry mistakes and allowed a duplicate invoice to nearly be paid twice.

**InvoiceGuard** assists accounts clerks by automating extraction, flagging math discrepancies and potential duplicates, supporting human corrections, and recording explicit review decisions with a complete audit trail — **without ever automatically authorizing or executing payments**.

---

## Features

- **Document Ingestion & Validation:** Drag-and-drop / browse upload for `PDF`, `PNG`, `JPG`, and `JPEG` (up to `15 MB`) with extension + binary signature + Apache PDFBox / ImageIO verification (rejects encrypted PDFs and malformed files before AI processing).
- **AI Multimodal Extraction (Server-Side Gemini):** Uses Google Gemini (`gemini-2.5-flash`) with strict JSON Schema structured output, prompt-injection isolation (`untrusted input`), verbatim invoice number preservation, `null` for unreadable fields, and raw JSON + evidence snippet retention.
- **Deterministic Financial Validation Engine:** Pure Java Java `BigDecimal` (`RoundingMode.HALF_UP`) rules checking vendor identity, invoice number, dates, currency, per-line `Qty × Unit Price = Line Total`, line-item sum vs. subtotal, `Subtotal + Tax - Discount = Grand Total`, negative values/credit notes, and tax-inclusive pricing heuristics.
- **3-Layer Duplicate Invoice Detection:**
  - **Layer 1 (`EXACT_FILE`):** SHA-256 binary checksum match.
  - **Layer 2 (`EXACT_IDENTITY`):** Normalized vendor name + normalized invoice number match, enforced atomically with PostgreSQL `pg_advisory_xact_lock` and partial unique indexes (`uq_canonical_file_sha256`, `uq_canonical_vendor_invoice`).
  - **Layer 3 (`POTENTIAL`):** Same vendor + matching grand total or date under a different invoice number, flagged for clerk judgment.
- **Human Review Workflow & State Machine:** `UPLOADED` → `PROCESSING` → `READY_FOR_REVIEW` / `NEEDS_REVIEW` / `FAILED` → `VERIFIED` / `REJECTED`. Clerks can edit any extracted field or line item, re-run deterministic validation, and record explicit `VERIFY` or `REJECT` decisions with mandatory comments on flagged/rejected items.
- **Immutable Audit Trail:** Append-only `audit_events` table recording `INVOICE_UPLOADED`, `EXTRACTION_STARTED`, `EXTRACTION_COMPLETED`, `EXTRACTION_FAILED`, `VALIDATION_COMPLETED`, `DUPLICATE_DETECTED`, `FIELD_CORRECTED` (with `old` → `new` field diffs), `INVOICE_VERIFIED` (`paymentAuthorized: false`), and `INVOICE_REJECTED`, exportable as CSV.
- **Stitch MCP Design System:** Built from Google Stitch MCP designs (`InvoiceGuard`) with responsive desktop/tablet/mobile layouts, tabular numerals, semantic status pills, and split-screen document preview + editable review form.

---

## Architecture

Clean **modular monolith** in Spring Boot 3.5 + Java 21, serving the built React + TypeScript SPA from the same origin (`/`):

```text
d:\SmartDocs
├── backend/                     # Java 21, Spring Boot 3.5.16, Maven Wrapper
│   └── src/main/java/com/invoiceguard/
│       ├── config/              # Render DATABASE_URL adapter, CORS, OpenAPI, error handler
│       ├── invoice/             # Entities, repositories, upload/list/preview APIs, transient store
│       ├── extraction/          # File signature validator, Gemini client, JSON parser, async workflow
│       ├── validation/          # Deterministic BigDecimal FinancialValidationEngine
│       ├── duplicate/           # NormalizationUtils & 3-layer DuplicateDetectionService
│       ├── review/              # Field corrections, diff auditing, VERIFY/REJECT state machine
│       ├── audit/               # Append-only audit event ledger & search/export APIs
│       ├── dashboard/           # KPIs, 7-status distribution, priority review queue
│       └── configuration/       # /api/health and non-secret /api/system/info
├── frontend/                    # React 19, TypeScript, Vite, Tailwind CSS v4
├── samples/                     # Synthetic test invoice generator + 6 sample PDF/PNG invoices
├── Dockerfile                   # Multi-stage build (Node 22 + Maven 3.9 + Temurin 21 JRE)
├── render.yaml                  # Render Blueprint (PostgreSQL + Docker Web Service)
├── QUESTIONS_AND_ASSUMPTIONS.md
├── VERIFICATION_LOG.md
└── AI_USAGE.md
```

---

## Technology Stack

- **Backend:** Java 21, Spring Boot 3.5.16 (`web`, `data-jpa`, `validation`, `actuator`), Apache PDFBox 3.0.4, SpringDoc OpenAPI (`2.8.17`), Maven Wrapper (`./mvnw`).
- **Database:** PostgreSQL (tested on PostgreSQL 18.6) + Flyway migrations (`V1__init_schema.sql`), `NUMERIC(19,4)` for money, `TIMESTAMPTZ`, `JSONB`, partial unique indexes.
- **AI:** Google Gemini REST API (`gemini-2.5-flash`) with `responseMimeType: "application/json"` and `responseSchema`.
- **Frontend:** React 19, TypeScript, Vite 6, Tailwind CSS v4, React Router 7.

---

## Local Setup Instructions

### Prerequisites
- Java 21+ (tested on Java 23)
- Node.js 20+ and npm (tested on Node 24)
- PostgreSQL 14+ running locally with a database named `invoiceguard`

### 1. Create Database
```sql
CREATE DATABASE invoiceguard;
```

### 2. Configure Environment Variables
Copy `.env.example` values into your shell or IDE run configuration (never commit `.env`):
- `SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5432/invoiceguard`
- `SPRING_DATASOURCE_USERNAME=postgres`
- `SPRING_DATASOURCE_PASSWORD=postgres`
- `GEMINI_API_KEY=<your-google-ai-studio-key>`

### 3. Run Backend & Tests
```powershell
cd backend
.\mvnw.cmd test
.\mvnw.cmd spring-boot:run
```

### 4. Run Frontend Dev Server (with `/api` proxy to `:8080`)
```powershell
cd frontend
npm install
npm run dev
```
Open `http://localhost:5173` (or build frontend into `backend/src/main/resources/static/` and access `http://localhost:8080`).

### 5. Generate Synthetic Sample Invoices
Sample PDF and PNG test files are already committed in [`samples/`](./samples/) and can be regenerated with [`samples/SampleInvoiceGenerator.java`](./samples/SampleInvoiceGenerator.java).

---

## Environment Variables

| Variable | Required | Default | Description |
|---|---|---|---|
| `SPRING_DATASOURCE_URL` | Local | `jdbc:postgresql://localhost:5432/invoiceguard` | JDBC connection URL (optional if `DATABASE_URL` is set) |
| `SPRING_DATASOURCE_USERNAME` | Local | `postgres` | PostgreSQL username |
| `SPRING_DATASOURCE_PASSWORD` | Local | `postgres` | PostgreSQL password |
| `DATABASE_URL` | Render | — | Render `postgres://` or `postgresql://` connection string (auto-converted to JDBC by `DatabaseUrlEnvironmentPostProcessor`) |
| `GEMINI_API_KEY` | Yes (for AI) | `""` | Server-side Google Gemini API key (never exposed to frontend) |
| `GEMINI_MODEL` | No | `gemini-2.5-flash` | Gemini model ID |
| `INVOICEGUARD_ENVIRONMENT` | No | `development` | `development` or `production` |
| `INVOICEGUARD_MAX_UPLOAD_MB` | No | `15` | Max upload size in MB |
| `CORS_ALLOWED_ORIGINS` | No | `http://localhost:5173,http://localhost:8080` | Comma-separated allowed CORS origins |
| `INVOICEGUARD_DEV_FAILURE_SIMULATOR_ENABLED` | No | `false` | Dev-only failure flag (ignored in `production`) |

---

## API Documentation

Interactive Swagger UI is served at `/swagger-ui.html` and OpenAPI JSON at `/v3/api-docs`.

| Method & Path | Purpose |
|---|---|
| `POST /api/invoices/upload` | Multipart upload (`file`, optional `uploadedBy`, `notes`, `sync=true/false`); validates binary type, hashes SHA-256, runs Layer 1 duplicate check, triggers Gemini extraction |
| `GET /api/invoices` | Paginated invoice list with `search`, `status`, `fromDate`, `toDate`, `sortBy`, `sortDir` |
| `GET /api/invoices/{id}` | Full invoice detail, line items, validation rules, duplicate details, raw extraction |
| `GET /api/invoices/{id}/preview` | Streams transient in-memory PDF/image preview while cached |
| `POST /api/invoices/{id}/retry-extraction` | Retries Gemini extraction on a `FAILED` invoice if transient bytes remain in memory |
| `PUT /api/invoices/{id}` | Saves clerk corrections, logs `FIELD_CORRECTED` diffs, re-runs duplicate & validation engines |
| `POST /api/invoices/{id}/review` | Records explicit `VERIFY` or `REJECT` decision (`paymentAuthorized: false`) |
| `GET /api/invoices/{id}/audit` | Chronological audit events for a specific invoice |
| `GET /api/audit` | Global searchable/paginated append-only audit log |
| `GET /api/dashboard/summary` | KPI counts, 7-status distribution, recent activity, priority queue |
| `GET /api/health` | Database connectivity, Flyway version, Gemini configuration status |
| `GET /api/system/info` | Non-secret runtime configuration & policy metadata |

---

## Database Design & Status State Machine

- **`invoices`**: UUID PK, file metadata & `file_sha256`, `storage_mode` (`TEMPORARY_IN_MEMORY`), extracted fields, `NUMERIC(19,4)` totals, `JSONB` raw extraction / validation / duplicate details, review fields, and partial unique indexes `uq_canonical_file_sha256` + `uq_canonical_vendor_invoice`.
- **`invoice_line_items`**: UUID PK, FK `invoice_id` (`ON DELETE CASCADE`), `line_index`, `description`, `quantity`, `unit_price`, `tax_rate`, `tax_amount`, `line_total`.
- **`audit_events`**: UUID PK, FK `invoice_id`, `event_type`, `actor_type` (`SYSTEM` / `CLERK`), `actor_name`, `summary`, `details_json` (`JSONB`), `created_at` (`TIMESTAMPTZ`).

**Status Lifecycle:**
- `UPLOADED`: File validated, SHA-256 hashed, Layer 1 duplicate check complete.
- `PROCESSING`: Gemini extraction in progress.
- `READY_FOR_REVIEW`: Extraction + validation + duplicate checks completed with 0 warnings/failures/duplicates; awaiting human confirmation.
- `NEEDS_REVIEW`: Flagged for human attention due to validation warnings/failures, duplicate match, or incomplete extraction.
- `FAILED`: AI extraction failed (e.g., invalid/missing key, timeout, malformed response); clerk can retry or enter fields manually.
- `VERIFIED`: Clerk explicitly verified invoice for downstream AP processing (**does NOT mean PAID**).
- `REJECTED`: Clerk explicitly rejected invoice (e.g., confirmed duplicate or invalid bill); releases canonical uniqueness lock for corrected resubmissions.

---

## Design Decisions, Assumptions & Known Limitations

- **Tax & Rounding Assumptions:** Assumes `Subtotal + Tax - Discount = Grand Total` with `±$0.02` per-line and `±$0.05` total rounding tolerance; detects tax-inclusive structures (`sum(lines) ≈ grandTotal` or `subtotal ≈ grandTotal`) as `WARNING` rather than false `FAIL`. Multi-tax-rate per-line breakdowns are summed into header `taxAmount` when present.
- **Transient File Processing (No Ephemeral Disk Persistence):** Because Render container disks are ephemeral and no external S3/GCS bucket is configured for the MVP, uploaded files are hashed and held in a bounded 25-entry in-memory LRU cache (`TEMPORARY_IN_MEMORY`) for immediate extraction and preview. Previews do not persist across container restarts, and the UI states this explicitly.
- **Authentication Limitation:** This public-demo MVP records an editable clerk identity (`M. Vance` default) for audit attribution rather than enforcing Spring Security SSO/RBAC login. It must not be exposed on an untrusted network as an unauthenticated production AP system without adding enterprise authentication.
- **Normalization Limits:** Stripping punctuation and trailing legal suffixes (`Ltd`, `Inc`, `Corp`, etc.) catches formatting variations (`CivicTech Infrastructure Ltd.` vs. `CivicTech Infrastructure Ltd`, `INV-2026-0401` vs. `INV 2026/0401`), but cannot match completely unrelated DBA names without a Vendor Master database.

---

## Render Deployment Guide

### Architecture Choice: Single Unified Service + Managed Render PostgreSQL
Using the root [`Dockerfile`](./Dockerfile) and [`render.yaml`](./render.yaml), Render builds the React frontend (`npm run build`) and embeds `dist/` into Spring Boot (`src/main/resources/static/`), exposing **one public HTTPS URL** with zero cross-origin issues.

### Required Render Services
1. **Render PostgreSQL (`invoiceguard-db`)** — Free or Starter plan.
2. **Render Web Service (`invoiceguard-app`, Docker runtime)** — Free or Starter plan, using `./Dockerfile` and health check `/api/health`.

### Steps to Deploy via Render Blueprint
1. Push this repository to GitHub.
2. In the Render Dashboard, click **New + → Blueprint** and select the GitHub repository (`render.yaml` is auto-detected).
3. When prompted for `GEMINI_API_KEY` (`sync: false` in `render.yaml`), paste a valid Google Gemini API key.
4. Click **Apply** — Render provisions PostgreSQL, builds the multi-stage Docker image, injects `DATABASE_URL`, runs Flyway `V1__init_schema.sql` on boot, and verifies `/api/health`.

### Render Free-Tier Operational Limitations (Important)
- **Web Service Spin-Down:** Free Render web services sleep after 15 minutes of inactivity; the first request after idle incurs a ~30–60s cold-start delay.
- **PostgreSQL 30-Day Expiration:** Render Free PostgreSQL databases expire 30 days after creation unless upgraded to a paid tier (`Starter`, ~$6–$7/mo).
- **Memory Limit (512 MB RAM):** The `Dockerfile` sets `JAVA_OPTS="-XX:MaxRAMPercentage=70.0 -XX:+UseSerialGC"` to fit comfortably inside Render's 512 MB free container limit.

---

## Challenge Deliverables Checklist

- [x] Stitch MCP design system & 7 screens (`Dashboard`, `Upload`, `Processing`, `All Invoices`, `Invoice Details & Review`, `Audit Log`, `System Info`)
- [x] Java 21 + Spring Boot 3.5 + PostgreSQL + Flyway backend with `BigDecimal` math & 3-layer duplicate detection
- [x] React + TypeScript + Vite frontend wired to live APIs
- [x] Automated unit & integration tests (17/17 passing against PostgreSQL) + 6 synthetic test invoices
- [x] [`QUESTIONS_AND_ASSUMPTIONS.md`](./QUESTIONS_AND_ASSUMPTIONS.md)
- [x] [`VERIFICATION_LOG.md`](./VERIFICATION_LOG.md)
- [x] [`AI_USAGE.md`](./AI_USAGE.md)
- [ ] GitHub repository pushed & live Render deployment verified *(in progress)*
