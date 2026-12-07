# InvoiceGuard — Verification Log

> Last updated after completing Gemini `gemini-3.5-flash-lite` integration, Layer 2 identity-duplicate fixes, manual correction diff/audit fixes, frontend/backend verification runs, and deployment/demo packaging.

## Project Links & Video Demonstration

- **GitHub Repository:** [https://github.com/shivarajrathod08/invoiceguard-ap-verification](https://github.com/shivarajrathod08/invoiceguard-ap-verification)
- **Live Application (Render):** [https://invoiceguard-1zfh.onrender.com/](https://invoiceguard-1zfh.onrender.com/)
- **Demo Video (3–5 min):** [Watch the InvoiceGuard Demo Video (Google Drive)](https://drive.google.com/file/d/1aUoGnsBkx8RF3ql8P9gjNB7Zr-JUwUWp/view?usp=sharing)

---

## 1. Automated Verification

### Backend Test Suite & Package Build
- **Command:** `.\mvnw.cmd test package` (run in `backend/` against local PostgreSQL 18.6)
- **Result:** **25 tests run, 0 failures, 0 errors, 0 skipped** — `BUILD SUCCESS`

| Test Class | Tests | Scope & Notes |
|---|---:|---|
| `FinancialValidationEngineTest` | 7 | Pure `BigDecimal` unit tests covering subtotal/line-item math, tax calculation, grand total reconciliation, date ordering, and missing-field rules (11 deterministic rules total). |
| `NormalizationAndParserTest` | 3 | Vendor/invoice normalization (case, whitespace, punctuation, Unicode normalization) and JSON extraction parser edge cases. |
| `GeminiExtractionClientTest` | 4 | Verifies `gemini-3.5-flash-lite` endpoint path, `x-goog-api-key` header, `thinkingConfig.thinkingLevel = "MINIMAL"`, non-thought JSON part extraction, and error handling against a local embedded `HttpServer`. |
| `InvoiceGuardApplicationTests` | 1 | Full Spring Boot context + Flyway PostgreSQL schema migration startup verification. |
| `InvoiceGuardIntegrationTest` | 10 | Full MockMvc + PostgreSQL 18.6 integration suite (`@MockitoBean GeminiExtractionClient` for deterministic offline execution): clean invoice flow, `FIN-003` mismatch & edit fix, Layer 1 SHA-256 duplicate, Layer 2 cross-file identity duplicate (including `REJECTED`/`VERIFIED` history and vendor formatting variations), same invoice number with different vendor, verification guardrail blocking duplicate override without explicit reviewer identity + comment, manual correction diff & unchanged-save guard, 2-thread concurrent upload, encrypted/unsupported file rejection (`400`), and timeout failure handling. |

### Frontend Production Build
- **Command:** `npm run build` (`tsc -b && vite build`, run in `frontend/`)
- **Result:** Passed with zero TypeScript or bundler errors (`dist/` built cleanly).

---

## 2. Manual End-to-End Verification (Live Gemini `gemini-3.5-flash-lite` + PostgreSQL)

Manual browser and API tests were executed locally against PostgreSQL 18.6 using a valid server-side `GEMINI_API_KEY` configured for `gemini-3.5-flash-lite`:

| Scenario | Observed Result |
|---|---|
| **Non-invoice upload (academic report PDF)** | Gemini left missing invoice identifiers empty/null without fabricating fields; deterministic validation flagged missing invoice/financial fields for human review. |
| **Synthetic sample invoice PDF (live extraction)** | Extracted vendor, invoice number, dates, line items, and totals accurately; deterministic engine passed **11 rules, 0 warnings, 0 failures** (`READY_FOR_REVIEW`). |
| **Manual correction & `FIELD_CORRECTED` audit** | Editing a header field (e.g., vendor address) and saving persisted the updated value to PostgreSQL, logged `FIELD_CORRECTED` with the accurate changed-field count and field names, suppressed false `FIELD_CORRECTED` events when no fields changed, and re-ran deterministic validation. |
| **Invoice verification (`VERIFIED`)** | Clerk review transitioned the invoice to `VERIFIED` for downstream AP processing, recording `paymentAuthorized: false` in the audit event and confirming no payment is executed. |
| **Layer 1 exact-file duplicate (`EXACT_FILE`)** | Re-uploading the identical PDF triggered SHA-256 checksum matching, raised an `EXACT_FILE` duplicate alert, and recorded `DUPLICATE_DETECTED`. |
| **Layer 2 cross-file identity duplicate (`EXACT_IDENTITY`)** | Uploading a separate PDF (`InvoiceGuard_Same_Invoice_Different_File.pdf`, different SHA-256 checksum) containing the same normalized vendor (`ABC OFFICE SUPPLIES LTD.`) and invoice number (`ABC-2026-1042`) triggered Layer 2 identity duplicate detection and recorded `DUPLICATE_DETECTED`. |
| **Duplicate verification guardrail & rejection** | Backend blocked verification of a flagged duplicate when an explicit reviewer identity or override reason was omitted; rejecting the duplicate (`REJECTED`) required and stored a mandatory audit reason. |
| **Synthetic edge-case suite (`samples/`)** | Verified poor-quality scan warnings (`test2`), incorrect grand total math (`test3`), missing required fields (`test5`), `POTENTIAL` duplicate detection (`test6`), unsupported `.txt` rejection (`400`), and encrypted PDF rejection (`400`). |

---

## 3. Deployment Status & Remaining Unverified / Out-of-Scope Items

- **Render Deployment (`render.yaml` / `Dockerfile`):** The application is deployed at [https://invoiceguard-1zfh.onrender.com/](https://invoiceguard-1zfh.onrender.com/) and demonstrated in the [Google Drive demo video](https://drive.google.com/file/d/1aUoGnsBkx8RF3ql8P9gjNB7Zr-JUwUWp/view?usp=sharing). However, no independent post-deploy `/api/health` probe was executed as part of this verification log.
- **>15 MB upload payload test:** Exceeding `spring.servlet.multipart.max-file-size` (`15MB`) has not been explicitly tested end-to-end in the browser.
- **Database outage UI simulation:** Live UI behavior during an active PostgreSQL outage has not been simulated manually.
- **Enterprise Auth / RBAC:** Intentionally not implemented in this MVP (audit attribution uses an editable reviewer identity rather than SSO/RBAC).
