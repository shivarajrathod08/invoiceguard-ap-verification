# AI Usage Disclosure — InvoiceGuard

This document transparently explains how AI tools were used during development, how Google Gemini is integrated at runtime, and how deterministic validation operates independently of AI.

---

## 1. AI Tools Used During Development

1. **Stitch MCP (Google Stitch):**
   - Used in Phase 2 to create the **InvoiceGuard** design system (`assets/409afe01f17f4ae6ad26b355a73a507a`) and generate the 7 application screens (`Dashboard`, `Upload Supplier Invoice`, `Invoice Processing`, `All Invoices`, `Invoice Details and Review`, `Audit History`, and `Settings & System Information`).
   - All generated HTML/CSS tokens, color palette (`#1E40AF` primary, `#F8F9FF` canvas, `#FFFFFF` cards), Inter typography, tabular numerals, and split-screen layout were inspected and used as the source of truth for the React + TypeScript implementation.
2. **AI Coding Assistant:**
   - Assisted throughout implementation, debugging, refactoring, test authoring, and documentation for the Spring Boot 3.5 modular monolith, Flyway PostgreSQL schema, React/TypeScript views, JUnit/MockMvc integration tests, `Dockerfile`, and `render.yaml`.
   - All generated or AI-assisted code and fixes were compiled, inspected, and verified via automated tests (`.\mvnw.cmd test package`, `npm run build`) and live end-to-end testing against PostgreSQL and Gemini.

---

## 2. How Google Gemini Is Used at Runtime

- **Role:** Advisory multimodal document data extraction only (`gemini-3.5-flash-lite` via server-side `GeminiExtractionClient` calling the Gemini REST `generateContent` endpoint). AI never performs deterministic financial validation, duplicate detection, review decisions, or payment authorization/execution.
- **Security & Isolation:**
  - The `GEMINI_API_KEY` is stored strictly on the backend via environment variables and transmitted only in the `x-goog-api-key` HTTP header. It is never exposed to the browser or committed to Git.
  - System instructions explicitly treat all text/visuals inside uploaded invoices as **untrusted data** to defend against prompt injection embedded in supplier documents.
- **Structured Output & Anti-Fabrication:**
  - Calls configure `thinkingConfig: { thinkingLevel: "MINIMAL" }`, `responseMimeType: "application/json"`, and a strict `responseSchema` matching `ExtractedInvoiceData`.
  - Gemini is instructed to return `null` for missing or unreadable fields, preserve invoice numbers verbatim (including leading zeros and punctuation), and record `extractionNotes` and `evidenceSnippets`.
  - Raw model JSON is persisted in `invoices.raw_extraction_json` for auditability, and `ExtractionResultParser` sanitizes and validates every field before saving.
- **Failure Handling:**
  - If `GEMINI_API_KEY` is missing, times out, returns HTTP 429/5xx, or produces malformed JSON, the invoice transitions honestly to `FAILED`, logs `EXTRACTION_FAILED` to `audit_events`, and allows the clerk to retry extraction or enter fields manually. No simulated AI output is ever substituted for real extraction.

---

## 3. Deterministic Validation & Duplicate Detection (Independent of AI)

**Critical Design Principle:** *AI extracts and proposes. Deterministic backend logic verifies. A human makes the final review decision.*

- **Financial Validation (`FinancialValidationEngine.java`):**
  - Implemented 100% in deterministic Java using `java.math.BigDecimal` (`RoundingMode.HALF_UP`) — never floating-point arithmetic and never delegated to Gemini.
  - Independently verifies required fields (`VND-001`, `INV-001`, `DAT-001`), date order (`DAT-002`), currency (`CUR-001`), per-line multiplication (`FIN-001`), line-sum vs. subtotal (`FIN-002`), `subtotal + tax - discount = grandTotal` (`FIN-003`), non-negative monetary values (`FIN-004`), and readability notes (`EXT-001`).
- **Duplicate Detection (`DuplicateDetectionService.java`):**
  - Layer 1: Exact binary SHA-256 checksum match.
  - Layer 2: Deterministic normalized vendor name + normalized invoice number match, enforced atomically via PostgreSQL `pg_advisory_xact_lock` and partial unique indexes (`uq_canonical_file_sha256`, `uq_canonical_vendor_invoice`).
  - Layer 3: Potential duplicate match on same vendor + matching grand total/date.

---

## 4. Developer Review & Verification

- Every SQL migration, `BigDecimal` rule, concurrency lock, duplicate check, error handler, and React component was inspected and tested against real PostgreSQL 18.6.
- **Automated suite (`25/25` backend tests + `npm run build`):** `GeminiExtractionClientTest` verifies the `gemini-3.5-flash-lite` HTTP/JSON contract against an embedded `HttpServer`, while `InvoiceGuardIntegrationTest` runs MockMvc + PostgreSQL 18.6 tests with `@MockitoBean GeminiExtractionClient` for deterministic offline execution.
- **Live manual end-to-end verification:** Live `gemini-3.5-flash-lite` extraction was executed locally with both a non-invoice PDF and synthetic sample invoice PDFs, along with manual correction, duplicate detection, and review workflows documented in [`VERIFICATION_LOG.md`](./VERIFICATION_LOG.md). The application is deployed on Render ([https://invoiceguard-1zfh.onrender.com/](https://invoiceguard-1zfh.onrender.com/)); see [`VERIFICATION_LOG.md`](./VERIFICATION_LOG.md) for the exact scope of verified tests and remaining untested edge cases.
