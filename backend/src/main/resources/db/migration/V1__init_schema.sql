CREATE TABLE invoices (
    id UUID PRIMARY KEY,
    original_filename VARCHAR(255) NOT NULL,
    content_type VARCHAR(100) NOT NULL,
    file_size_bytes BIGINT NOT NULL,
    file_sha256 VARCHAR(64) NOT NULL,
    storage_mode VARCHAR(40) NOT NULL,
    status VARCHAR(32) NOT NULL,
    uploaded_by VARCHAR(120),
    upload_notes TEXT,

    vendor_name VARCHAR(255),
    normalized_vendor_name VARCHAR(255),
    vendor_address TEXT,
    vendor_tax_id VARCHAR(100),
    invoice_number VARCHAR(120),
    normalized_invoice_number VARCHAR(120),
    invoice_date DATE,
    due_date DATE,
    currency VARCHAR(16),
    purchase_order_number VARCHAR(120),
    subtotal NUMERIC(19, 4),
    tax_rate NUMERIC(9, 4),
    tax_amount NUMERIC(19, 4),
    discount_amount NUMERIC(19, 4),
    grand_total NUMERIC(19, 4),

    ai_model VARCHAR(80),
    extraction_notes TEXT,
    evidence_snippets_json JSONB,
    raw_extraction_json JSONB,
    extraction_error TEXT,

    validation_results_json JSONB,
    validation_passed_count INTEGER NOT NULL DEFAULT 0,
    validation_warning_count INTEGER NOT NULL DEFAULT 0,
    validation_fail_count INTEGER NOT NULL DEFAULT 0,

    duplicate_status VARCHAR(32) NOT NULL DEFAULT 'NONE',
    duplicate_match_invoice_id UUID REFERENCES invoices(id) ON DELETE SET NULL,
    duplicate_details_json JSONB,

    reviewed_by VARCHAR(120),
    review_comment TEXT,
    reviewed_at TIMESTAMPTZ,

    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE invoice_line_items (
    id UUID PRIMARY KEY,
    invoice_id UUID NOT NULL REFERENCES invoices(id) ON DELETE CASCADE,
    line_index INTEGER NOT NULL,
    description TEXT,
    quantity NUMERIC(19, 4),
    unit_price NUMERIC(19, 4),
    tax_rate NUMERIC(9, 4),
    tax_amount NUMERIC(19, 4),
    line_total NUMERIC(19, 4)
);

CREATE TABLE audit_events (
    id UUID PRIMARY KEY,
    invoice_id UUID NOT NULL REFERENCES invoices(id) ON DELETE CASCADE,
    event_type VARCHAR(64) NOT NULL,
    actor_type VARCHAR(32) NOT NULL,
    actor_name VARCHAR(120) NOT NULL,
    summary TEXT NOT NULL,
    details_json JSONB,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_invoices_status ON invoices(status);
CREATE INDEX idx_invoices_created_at ON invoices(created_at DESC);
CREATE INDEX idx_invoices_invoice_date ON invoices(invoice_date);
CREATE INDEX idx_invoices_sha256 ON invoices(file_sha256);
CREATE INDEX idx_invoices_norm_vendor_inv ON invoices(normalized_vendor_name, normalized_invoice_number);
CREATE INDEX idx_invoices_dup_status ON invoices(duplicate_status);

CREATE UNIQUE INDEX uq_canonical_file_sha256
    ON invoices(file_sha256)
    WHERE duplicate_status IN ('NONE', 'POTENTIAL') AND status <> 'REJECTED';

CREATE UNIQUE INDEX uq_canonical_vendor_invoice
    ON invoices(normalized_vendor_name, normalized_invoice_number)
    WHERE normalized_vendor_name IS NOT NULL
      AND normalized_invoice_number IS NOT NULL
      AND duplicate_status IN ('NONE', 'POTENTIAL')
      AND status <> 'REJECTED';

CREATE INDEX idx_line_items_invoice_id ON invoice_line_items(invoice_id, line_index);
CREATE INDEX idx_audit_events_invoice_id ON audit_events(invoice_id, created_at DESC);
CREATE INDEX idx_audit_events_created_at ON audit_events(created_at DESC);
CREATE INDEX idx_audit_events_event_type ON audit_events(event_type);
