# Questions & Assumptions — InvoiceGuard (City Council Accounts Payable)

This document separates **confirmed challenge requirements** from **stakeholder questions** we would ask the city council accounts payable team, along with the **MVP assumptions** made so the application can operate reliably today without guessing unconfirmed municipal policies.

---

## 1. Confirmed Challenge Requirements vs. Implementation Assumptions

### Confirmed Requirements (from Challenge Brief)
1. Accept supplier invoices in PDF and scanned image formats (PNG, JPG/JPEG).
2. Extract key invoice metadata and line items automatically (vendor, invoice number, dates, currency, PO number, line items, subtotal, tax, discount, grand total).
3. Validate extracted data deterministically without trusting AI arithmetic.
4. Detect duplicate invoices and prevent the same invoice from being paid twice.
5. Flag missing, inconsistent, or suspicious fields for human review rather than fabricating data.
6. Allow clerks to edit extracted fields, re-run validation, and record explicit verify/reject decisions.
7. Maintain a persistent audit trail of uploads, extraction, validation, duplicate flags, edits, and decisions.
8. **Strict guardrail:** The tool assists clerk verification only and **must never automatically authorize or execute payments**.

### Implementation Assumptions (Pending Stakeholder Confirmation)
Every behavior below is an explicit MVP assumption designed to be conservative (flagging ambiguity for human review rather than silently passing it).

---

## 2. Questions for the City Council Accounts Team & MVP Assumptions

### 1. What invoice formats and languages are received?
- **Question:** Besides PDF, PNG, and JPEG, do suppliers send multi-page TIFF scans, DOCX/XLSX attachments, e-invoices (UBL/XML), or non-English / bilingual invoices?
- **MVP Assumption:** The MVP supports PDF, PNG, JPG, and JPEG up to 15 MB per file, targeting English-language invoices (with ISO dates and standard numerals). Other formats are rejected cleanly at upload with a clear error message.
- **Impact on MVP:** File validation checks both extensions and actual binary signatures/decodability (rejecting encrypted PDFs and corrupted images before calling AI).

### 2. What is the typical invoice volume per week?
- **Question:** How many invoices arrive weekly (e.g., 200 vs. 2,000), and do they arrive in large end-of-month batches or continuously?
- **MVP Assumption:** Moderate weekly municipal volume ("hundreds per week") handled by a clean modular monolith with asynchronous virtual/worker-pool extraction (`2–6` concurrent workers) and paginated database queries.
- **Impact on MVP:** No message broker (Kafka/RabbitMQ) is introduced; PostgreSQL + Spring `@Async` provides reliable throughput for this scale.

### 3. Is there an approved supplier master database?
- **Question:** Does the council maintain an authoritative Vendor Master list (with vendor IDs, legal names, and Tax/GST numbers) that we should cross-check?
- **MVP Assumption:** No external ERP/Vendor Master integration is available in this standalone MVP. Vendor names and Tax/GST numbers are extracted from the invoice and checked against previously ingested invoices in PostgreSQL.
- **Impact on MVP:** Missing Tax/GST ID produces a `WARNING` (`VND-002`) rather than a hard `FAIL` so clerks can verify against the council's offline vendor registry.

### 4. How are supplier names and identifiers verified?
- **Question:** Can the same vendor appear under trading names vs. legal names (e.g., "CivicTech" vs. "CivicTech Infrastructure Ltd.") or multiple branch Tax IDs?
- **MVP Assumption:** Vendor names are normalized deterministically for duplicate comparison by lowercasing, stripping punctuation, collapsing whitespace, and removing common trailing legal suffixes (`Ltd`, `Inc`, `Corp`, `LLC`, etc.).
- **Impact on MVP:** Normalization catches common formatting differences without requiring an external vendor master, though completely distinct DBAs (doing-business-as names) remain a documented limitation.

### 5. Are invoice numbers unique per supplier?
- **Question:** Does every supplier guarantee unique invoice numbers, or can two different suppliers reuse simple numbers like `INV-001`? Also, can a supplier reissue an invoice with the same number after a credit/revision?
- **MVP Assumption:** Invoice numbers are unique **per normalized supplier** (not globally across all vendors), and rejected invoices (`status = REJECTED`) release the uniqueness lock so a corrected resubmission is not permanently blocked.
- **Impact on MVP:** Enforced via PostgreSQL partial unique index on `(normalized_vendor_name, normalized_invoice_number)` where `duplicate_status IN ('NONE', 'POTENTIAL') AND status <> 'REJECTED'`, combined with `pg_advisory_xact_lock` for concurrency safety.

### 6. Are purchase orders (POs) mandatory?
- **Question:** Are all council invoices required to reference an approved PO number, or are utilities, emergency repairs, and small purchases exempt?
- **MVP Assumption:** PO numbers are extracted when present (`purchaseOrderNumber`), but missing PO numbers are not treated as hard validation failures (`PASS` when absent).
- **Impact on MVP:** Legitimate non-PO utility/service bills are not falsely blocked.

### 7. What tax and rounding rules are used?
- **Question:** Which tax regimes apply (GST/HST/VAT/sales tax), are invoices ever tax-inclusive at the line-item level, and what rounding tolerance (e.g., 1–5 cents) is acceptable?
- **MVP Assumption:**
  - Standard calculation assumes `Subtotal + Tax - Discount = Grand Total`.
  - Line-item math allows `±$0.02` rounding tolerance (`Qty × Unit Price vs. Line Total`).
  - Subtotal and grand total comparisons allow `±$0.05` rounding tolerance.
  - If `sum(lineTotals) ≈ Grand Total` or `Subtotal ≈ Grand Total` while `TaxAmount > 0`, the engine flags `WARNING` (`Possible tax-inclusive pricing`) instead of falsely marking it `FAIL`.
- **Impact on MVP:** Prevents false rejections on tax-inclusive invoices while ensuring clerks review non-standard tax layouts.

### 8. Are credit notes and revised invoices common?
- **Question:** How frequently do suppliers send negative credit notes or revised/amended invoices referencing an original invoice number?
- **MVP Assumption:** Negative monetary amounts trigger a `WARNING` (`FIN-004`: `"Possible credit note or negative adjustment"`) for human confirmation rather than failing or silently passing. Revised invoices with identical `vendor + invoiceNumber` are flagged as `EXACT_IDENTITY` duplicates until the prior invoice is rejected or the clerk explicitly documents an override.

### 9. What should happen when an invoice is a potential duplicate?
- **Question:** Should potential duplicates (same vendor + identical amount or date, different invoice number) be automatically blocked or routed for clerk review?
- **MVP Assumption:** Layer 1 (`EXACT_FILE` via SHA-256), Layer 2 (`EXACT_IDENTITY` via normalized vendor + invoice #), and Layer 3 (`POTENTIAL` via vendor + amount/date) all route the invoice to `NEEDS_REVIEW` with an explicit Duplicate Alert Banner showing the matched invoice reference and matching fields. Nothing is silently dropped or auto-paid.

### 10. Who is authorized to verify or reject an invoice?
- **Question:** Are there role tiers (AP Clerk vs. Finance Controller) or dollar-value thresholds for approval?
- **MVP Assumption:** Full enterprise SSO/RBAC authentication is out of scope for this public-demo MVP. The clerk enters/selects their active clerk identity (`M. Vance` default) in the UI, and all actions (`INVOICE_UPLOADED`, `FIELD_CORRECTED`, `INVOICE_VERIFIED`, `INVOICE_REJECTED`) attribute that clerk identity in the audit log. This limitation is explicitly documented in the README and UI.

### 11. Is there a required multi-person approval process?
- **Question:** Do high-value invoices (e.g., `> $10,000`) require dual sign-off or department head approval?
- **MVP Assumption:** Authentication/RBAC is **not implemented** in this MVP; single-step human clerk review (`VERIFIED` or `REJECTED`) attributes actions to an editable reviewer identity (`reviewerName`). Gemini AI extraction is strictly advisory—only deterministic backend rules validate calculations/completeness, and only human clerks decide `VERIFIED` or `REJECTED`. Verification (`VERIFIED`) clears an invoice for downstream AP processing only and **never** authorizes or executes payment (`VERIFIED` ≠ `PAID`; payment execution is outside scope). An enforced backend guardrail requires an explicit reviewer identity and non-blank audit comment whenever verifying an invoice that still has `FAIL` validation rules or **any** duplicate flag (`EXACT_FILE`, `EXACT_IDENTITY`, or `POTENTIAL`), recording `duplicateOverride: true` in the audit trail. Similarly, `POTENTIAL` duplicates always require human review before approval, and `REJECTED` requires a mandatory audit reason.

### 12. What information must be retained for audit and compliance?
- **Question:** What statutory audit fields (actor identity, UTC timestamps, field-level before/after diffs, raw OCR output) are required by municipal auditors?
- **MVP Assumption:** Structured invoice records, line items, validation results, and every lifecycle transition are persisted in PostgreSQL. Each action appends an immutable record to `audit_events` with UTC timestamp, `eventType`, `actorType` (`SYSTEM` or `CLERK`), `actorName`, human-readable `summary`, and structured `details_json` (including field-level `old` → `new` diffs on `FIELD_CORRECTED` only when fields actually change, `DUPLICATE_DETECTED` across exact-file, identity, and potential duplicate layers, and `paymentAuthorized: false` on `INVOICE_VERIFIED`). Raw Gemini JSON and evidence snippets are persisted on `invoices`.

### 13. What are the document retention requirements?
- **Question:** Must original PDF/image files be archived in immutable cloud object storage for 7+ years?
- **MVP Assumption:** Structured invoice records, line items, validation findings, duplicate flags, and audit history persist durably in PostgreSQL. However, because no external S3/GCS bucket is provisioned for this MVP and container filesystems on Render are ephemeral, uploaded binary files are hashed (SHA-256) and held only transiently in memory (`InMemoryDocumentPreviewStore` / `TEMPORARY_IN_MEMORY`, bounded 25-item preview cache). No false claim of permanent file storage is made; original file bytes are not persisted across container restarts.

### 14. What security and privacy requirements apply?
- **Question:** Do supplier invoices contain PII (sole-trader names, bank details, home addresses) requiring encryption at rest, data residency, or AI provider opt-out agreements?
- **MVP Assumption:** Gemini API keys are strictly server-side; raw invoice bytes are never persisted to unencrypted ephemeral disk; prompt-injection isolation instructs Gemini to treat document text strictly as untrusted data; and the public demo uses **only synthetic invoices**. Production council rollout would require enterprise data-processing agreements and authenticated access control.

### 15. Does the council use an existing accounting or payment system?
- **Question:** Which ERP / financial system (e.g., SAP, Oracle, Microsoft Dynamics, TechnologyOne, QuickBooks) executes disbursements?
- **MVP Assumption:** No ERP export or payment gateway integration is included. `VERIFIED` strictly means "verified by clerk for downstream AP processing" and never implies `PAID`.

### 16. Should the tool integrate with that system in the future?
- **Question:** Should verified invoices be exported via REST webhook, CSV/EDI batch, or SFTP into the council's ERP?
- **MVP Assumption:** The modular monolith architecture exposes clean REST endpoints, OpenAPI 3 specification (`/v3/api-docs`), and PostgreSQL schema so a future `erp-export` adapter module can consume `VERIFIED` invoices without refactoring core extraction, validation, or duplicate engines.
