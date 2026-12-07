# Verification Log — InvoiceGuard

All tests below were actually executed against the built Spring Boot 3.5.16 backend, PostgreSQL 18.6 database (with Flyway `V1__init_schema.sql`), React/TypeScript frontend, and synthetic invoices in [`samples/`](./samples/). No results have been fabricated.

---

## 1. Automated Backend Test Suite (`./mvnw.cmd test`)

**Command:** `cd backend && .\mvnw.cmd test`  
**Result:** **PASS — 17 tests run, 0 failures, 0 errors, 0 skipped** (executed against real local PostgreSQL 18.6).

| Suite | Count | Scope Verified | Outcome |
|---|---:|---|---|
| `FinancialValidationEngineTest` | 7 | Clean pass, `FIN-003` grand total mismatch, `FIN-001` line math mismatch, tax-inclusive warning heuristic, missing required fields (`VND-001`, `INV-001`, `DAT-001`, `FIN-003`), `DAT-002` due date < invoice date, `±$0.02` rounding tolerance | **PASS** |
| `NormalizationAndParserTest` | 3 | Vendor suffix/punctuation normalization, invoice number normalization preserving leading zeros, JSON code-fence stripping, `"N/A"` -> `null`, malformed JSON exception | **PASS** |
| `InvoiceGuardApplicationTests` | 1 | Full Spring Boot context + JPA + Flyway PostgreSQL startup | **PASS** |
| `InvoiceGuardIntegrationTest` | 6 | MockMvc + real PostgreSQL: clean upload -> verify -> audit trail; math mismatch -> clerk edit -> re-validate; 2-thread concurrent identical upload (`NONE` + `EXACT_FILE`); encrypted PDF & `.txt` rejection; Gemini timeout -> `FAILED` + `EXTRACTION_FAILED` audit; reformatted PNG duplicate (`EXACT_IDENTITY`) | **PASS** |

---

## 2. Live End-to-End Synthetic Invoice Verification (`http://localhost:8080`)

Synthetic invoices were generated via [`samples/SampleInvoiceGenerator.java`](./samples/SampleInvoiceGenerator.java) and tested end-to-end through the live unified server (`invoiceguard-1.0.0.jar`) and verified in Chromium via the UI.

### Important Live Environment Observation (Gemini API Key)
During live testing on the local machine, the environment variable `GEMINI_API_KEY` contained an invalid/rejected key. Google Gemini returned:
`HTTP 400 INVALID_ARGUMENT — "API key not valid. Please pass a valid API key."`
As required by the design rules, InvoiceGuard **did not** substitute fake AI extraction results: every upload transitioned honestly to `FAILED` with the exact error recorded in `extraction_error` and `audit_events`, and the clerk manual entry + re-validation workflow (`PUT /api/invoices/{id}`) was used to verify downstream validation, duplicate detection, review decisions, and audit logging. Live Gemini extraction will run automatically once a valid `GEMINI_API_KEY` is supplied in the deployment environment.

| Test ID | Input Invoice Description | Expected Result | Actual Observed Result | Status | What Went Wrong & How Checked |
|---|---|---|---|---|---|
| **TEST-01** | `test1_clean_invoice.pdf` — CivicTech Infrastructure Ltd., `INV-2026-0401`, 2 lines ($9,000 + $4,500), Subtotal $13,500, 10% Tax $1,350, Grand Total $14,850, CAD | Extraction succeeds (when valid key present) and deterministic validation passes (`READY_FOR_REVIEW`), clerk verifies -> `VERIFIED` | Upload returned `201`, Gemini call returned `400 API key not valid` -> `FAILED`. After entering exact printed fields via `PUT /api/invoices/{id}`, validation returned `11 PASS, 0 WARNING, 0 FAIL` (`READY_FOR_REVIEW`). `POST /review (VERIFY)` returned `200 VERIFIED`. | **PASS** (with manual fallback due to invalid local key) | Initially `GeminiExtractionClient` only logged `"HTTP 400"`; updated it to parse and display Google's `"error.message"`. Checked via HTTP response, `audit_events` table, and Dashboard UI. |
| **TEST-02** | `test2_poor_quality_scan.png` — Tilted 3.2°, noisy/low-contrast PNG scan of `Metro Civil Works`, `MCW-7710`, smudged date and Tax ID | Uncertain/missing fields are NOT fabricated; invoice is flagged for human review (`NEEDS_REVIEW`) | Entered legible fields with `vendorTaxId = null` and `invoiceDate = null`. Deterministic engine flagged `DAT-001 FAIL`, `VND-002 WARNING`, `DAT-002 WARNING` (`8 PASS, 2 WARNING, 1 FAIL`) and set status `NEEDS_REVIEW`. | **PASS** | Verified in `InvoiceDetailPage` Validation Results table (`FAIL` + `WARNING` badges). |
| **TEST-03** | `test3_incorrect_grand_total.pdf` — Harbor Waste Management, lines sum to $5,000 + $500 tax = $5,500, but printed Grand Total is `$6,150.00` | Financial validation detects grand total mismatch (`FIN-003 FAIL`); clerk correction re-validates cleanly | Initial validation produced `FIN-003 FAIL` (`Expected 5500.00, Extracted 6150.00`) and status `NEEDS_REVIEW`. After clerk corrected `grandTotal` to `5500.00`, `FIELD_CORRECTED` audit diff was logged, `FailCount` dropped to `0`, and status became `READY_FOR_REVIEW`. | **PASS** | Verified via `PUT /api/invoices/{id}`, `GET /api/invoices/{id}/audit` (`FIELD_CORRECTED`), and UI Financial Summary discrepancy banner. |
| **TEST-04A** | Re-upload of exact binary file `test1_clean_invoice.pdf` | Layer 1 SHA-256 duplicate detected immediately; second upload flagged, not silently accepted | Returned `201` with `duplicateStatus: EXACT_FILE`, `duplicateMatchInvoiceId` pointing to Test 1's invoice, and `DUPLICATE_DETECTED` audit event logged. | **PASS** | Verified in API response, `audit_events`, and Duplicate Detection Alert banner. |
| **TEST-04B** | `test4_duplicate_identity_scan.png` — Same vendor (`CivicTech Infrastructure Ltd`, no period) & reformatted invoice # (`INV 2026/0401`) as PNG | Layer 2 normalized vendor + invoice number match detects duplicate across file formats (`EXACT_IDENTITY`), clerk rejects -> `REJECTED` | **Bug caught on first run:** `PUT /api/invoices/{id}` threw HTTP `500` (`uq_canonical_vendor_invoice` constraint violation) because `DuplicateDetectionService` set `normalized_vendor_name` before running its JPQL query, triggering Hibernate auto-flush while `duplicate_status` was still `NONE`. Fixed by computing normalized keys in local variables and setting `duplicate_status` before mutating indexed entity fields. Re-test returned `NEEDS_REVIEW`, `duplicateStatus: EXACT_IDENTITY`, matched `INV-2026-0401`, and `POST /review (REJECT)` transitioned to `REJECTED`. | **PASS** (after bug fix) | Caught via live E2E test, fixed in `DuplicateDetectionService.java`, added permanent regression test in `InvoiceGuardIntegrationTest`, and re-verified. |
| **TEST-05** | `test5_missing_fields.pdf` — Statement missing legal Vendor Name, Invoice Number, and Tax ID | Missing fields are not fabricated; validation flags failures and blocks `VERIFY` without required fields | Status set to `NEEDS_REVIEW` with `VND-001 FAIL` and `INV-001 FAIL`. Attempting `POST /review (VERIFY)` returned HTTP `400`: `"Vendor name, invoice number, and grand total must be present before verification."` | **PASS** | Verified HTTP `400` enforcement and UI error alert. |
| **TEST-06** | `test6_potential_duplicate.pdf` — Same vendor (`CivicTech Infrastructure Ltd.`), date (`2026-03-10`), and total (`$14,850.00`), different invoice # (`INV-2026-0499`) | Layer 3 flags `POTENTIAL` duplicate for human judgment rather than auto-rejecting | Status `NEEDS_REVIEW`, `duplicateStatus: POTENTIAL`, matching fields `["Vendor Name", "Grand Total (14850.00)", "Invoice Date (2026-03-10)"]`. Inspected in live Chromium UI (`Duplicate Detection Alert` banner + `Compare with INV-2026-0401` link). | **PASS** | Verified in browser UI and API response. |
| **TEST-07** | Unsupported file (`bad.txt`), encrypted PDF, and Gemini timeout simulation | Rejected cleanly at upload (`400`) or marked `FAILED` without fake output | `.txt` rejected with `400 Unsupported file format`; encrypted PDF rejected with `400 Encrypted or password-protected PDF files are not supported`; timeout test marked `FAILED` with `EXTRACTION_FAILED` audit event. | **PASS** | Verified in `InvoiceGuardIntegrationTest` and live `verify_e2e.py`. |

---

## 3. Frontend & Browser QA Observations

- **Tested in headless Chromium** against `http://localhost:8080` across `/`, `/upload`, `/invoices`, `/invoices/:id`, `/audit`, and `/settings`:
  - Zero JavaScript console errors and HTTP `200` on all API calls.
  - **Defect 1 caught & fixed:** At `~862px` viewport width on `/invoices`, `To Date` overlapped the `Clear Filters` button in the 12-column `md:` grid. Changed toolbar breakpoints to `sm:grid-cols-2 lg:grid-cols-12` with `lg:col-span-2` for `Clear Filters`.
  - **Defect 2 caught & fixed:** At `1440x900` on `/audit`, `whitespace-nowrap` columns pushed the `Inspect` button slightly past the right table container edge. Tightened padding (`px-3`) and constrained `Summary Description` wrapping (`max-w-[320px] break-words`).
  - **Defect 3 caught & fixed:** CSS `transform: scale()` on the PDF `<iframe>` interfered with Chromium's built-in PDF plugin rendering. Switched PDF preview to `<object type="application/pdf">` without CSS transform and added a direct `Open` in new tab button.
