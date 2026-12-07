import { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { api } from '../api/client';
import { DuplicateBadge, StatusBadge, formatBytes, formatMoney } from '../components/StatusBadge';
import type { AuditEvent, InvoiceDetail, InvoiceUpdatePayload, ValidationRuleStatus } from '../types/invoice';

interface EditableLineItem {
  description: string;
  quantity: string;
  unitPrice: string;
  taxRate: string;
  taxAmount: string;
  lineTotal: string;
}

interface InvoiceDetailPageProps {
  clerkName: string;
}

function toNumOrNull(val: string): number | null {
  const trimmed = val.trim();
  if (!trimmed) return null;
  const n = Number(trimmed);
  return Number.isFinite(n) ? n : null;
}

function numToStr(val: number | string | null | undefined): string {
  if (val === null || val === undefined) return '';
  return String(val);
}

function ruleStatusBadge(status: ValidationRuleStatus) {
  if (status === 'PASS') {
    return (
      <span className="inline-flex items-center px-2.5 py-0.5 rounded-full bg-primary-fixed border border-primary-fixed-dim text-on-primary-fixed-variant text-[11px] font-semibold">
        PASS
      </span>
    );
  }
  if (status === 'WARNING') {
    return (
      <span className="inline-flex items-center px-2.5 py-0.5 rounded-full bg-tertiary-fixed border border-tertiary-fixed-dim text-on-tertiary-fixed-variant text-[11px] font-semibold">
        WARNING
      </span>
    );
  }
  return (
    <span className="inline-flex items-center px-2.5 py-0.5 rounded-full bg-error-container border border-error text-on-error-container text-[11px] font-semibold">
      FAIL
    </span>
  );
}

export function InvoiceDetailPage({ clerkName }: InvoiceDetailPageProps) {
  const { id } = useParams<{ id: string }>();

  const [invoice, setInvoice] = useState<InvoiceDetail | null>(null);
  const [auditEvents, setAuditEvents] = useState<AuditEvent[]>([]);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [zoom, setZoom] = useState(100);
  const [bannerMsg, setBannerMsg] = useState<{ type: 'success' | 'info' | 'error'; text: string } | null>(null);

  // Editable form state
  const [vendorName, setVendorName] = useState('');
  const [vendorTaxId, setVendorTaxId] = useState('');
  const [vendorAddress, setVendorAddress] = useState('');
  const [invoiceNumber, setInvoiceNumber] = useState('');
  const [purchaseOrderNumber, setPurchaseOrderNumber] = useState('');
  const [invoiceDate, setInvoiceDate] = useState('');
  const [dueDate, setDueDate] = useState('');
  const [currency, setCurrency] = useState('');
  const [subtotal, setSubtotal] = useState('');
  const [taxRate, setTaxRate] = useState('');
  const [taxAmount, setTaxAmount] = useState('');
  const [discountAmount, setDiscountAmount] = useState('');
  const [grandTotal, setGrandTotal] = useState('');
  const [lineItems, setLineItems] = useState<EditableLineItem[]>([]);
  const [reviewComment, setReviewComment] = useState('');

  const syncFormFromInvoice = (inv: InvoiceDetail) => {
    setVendorName(inv.vendorName ?? '');
    setVendorTaxId(inv.vendorTaxId ?? '');
    setVendorAddress(inv.vendorAddress ?? '');
    setInvoiceNumber(inv.invoiceNumber ?? '');
    setPurchaseOrderNumber(inv.purchaseOrderNumber ?? '');
    setInvoiceDate(inv.invoiceDate ?? '');
    setDueDate(inv.dueDate ?? '');
    setCurrency(inv.currency ?? '');
    setSubtotal(numToStr(inv.subtotal));
    setTaxRate(numToStr(inv.taxRate));
    setTaxAmount(numToStr(inv.taxAmount));
    setDiscountAmount(numToStr(inv.discountAmount));
    setGrandTotal(numToStr(inv.grandTotal));
    setReviewComment(inv.reviewComment ?? '');
    setLineItems(
      (inv.lineItems ?? []).map((li) => ({
        description: li.description ?? '',
        quantity: numToStr(li.quantity),
        unitPrice: numToStr(li.unitPrice),
        taxRate: numToStr(li.taxRate),
        taxAmount: numToStr(li.taxAmount),
        lineTotal: numToStr(li.lineTotal),
      }))
    );
  };

  const loadAll = async () => {
    if (!id) return;
    setLoading(true);
    try {
      const [inv, events] = await Promise.all([api.getInvoice(id), api.getInvoiceAudit(id)]);
      setInvoice(inv);
      setAuditEvents(events);
      syncFormFromInvoice(inv);
    } catch (e) {
      setBannerMsg({
        type: 'error',
        text: e instanceof Error ? e.message : 'Unable to load invoice details.',
      });
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    void loadAll();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [id]);

  const handleSaveCorrections = async () => {
    if (!id || busy) return;
    setBusy(true);
    setBannerMsg(null);
    try {
      const payload: InvoiceUpdatePayload = {
        vendorName: vendorName.trim() || null,
        vendorAddress: vendorAddress.trim() || null,
        vendorTaxId: vendorTaxId.trim() || null,
        invoiceNumber: invoiceNumber.trim() || null,
        invoiceDate: invoiceDate || null,
        dueDate: dueDate || null,
        currency: currency.trim() || null,
        purchaseOrderNumber: purchaseOrderNumber.trim() || null,
        subtotal: toNumOrNull(subtotal),
        taxRate: toNumOrNull(taxRate),
        taxAmount: toNumOrNull(taxAmount),
        discountAmount: toNumOrNull(discountAmount),
        grandTotal: toNumOrNull(grandTotal),
        lineItems: lineItems.map((li) => ({
          description: li.description.trim() || null,
          quantity: toNumOrNull(li.quantity),
          unitPrice: toNumOrNull(li.unitPrice),
          taxRate: toNumOrNull(li.taxRate),
          taxAmount: toNumOrNull(li.taxAmount),
          lineTotal: toNumOrNull(li.lineTotal),
        })),
        editedBy: clerkName,
      };
      const previousLatestCorrectionId = auditEvents.find((e) => e.eventType === 'FIELD_CORRECTED')?.id ?? null;
      const updated = await api.updateInvoice(id, payload);
      const events = await api.getInvoiceAudit(id);
      const newLatestCorrectionId = events.find((e) => e.eventType === 'FIELD_CORRECTED')?.id ?? null;
      setInvoice(updated);
      setAuditEvents(events);
      syncFormFromInvoice(updated);
      if (newLatestCorrectionId && newLatestCorrectionId !== previousLatestCorrectionId) {
        setBannerMsg({
          type: 'success',
          text: 'Corrections saved, audit event recorded, and deterministic validation re-run.',
        });
      } else {
        setBannerMsg({
          type: 'info',
          text: 'No field changes detected — existing values kept without recording a correction event.',
        });
      }
    } catch (e) {
      setBannerMsg({
        type: 'error',
        text: e instanceof Error ? e.message : 'Failed to save corrections.',
      });
    } finally {
      setBusy(false);
    }
  };

  const handleDecision = async (decision: 'VERIFY' | 'REJECT') => {
    if (!id || busy) return;
    setBusy(true);
    setBannerMsg(null);
    try {
      const updated = await api.reviewInvoice(id, {
        decision,
        reviewerName: clerkName,
        comment: reviewComment.trim(),
      });
      const events = await api.getInvoiceAudit(id);
      setInvoice(updated);
      setAuditEvents(events);
      setBannerMsg({
        type: 'success',
        text:
          decision === 'VERIFY'
            ? 'Invoice verified for downstream AP processing (payment is NOT executed automatically).'
            : 'Invoice marked as REJECTED and logged to audit trail.',
      });
    } catch (e) {
      setBannerMsg({
        type: 'error',
        text: e instanceof Error ? e.message : 'Failed to submit review decision.',
      });
    } finally {
      setBusy(false);
    }
  };

  const updateLineItem = (idx: number, patch: Partial<EditableLineItem>) => {
    setLineItems((prev) =>
      prev.map((item, i) => {
        if (i !== idx) return item;
        const next = { ...item, ...patch };
        if ('quantity' in patch || 'unitPrice' in patch) {
          const q = Number(next.quantity);
          const u = Number(next.unitPrice);
          if (next.quantity.trim() !== '' && next.unitPrice.trim() !== '' && Number.isFinite(q) && Number.isFinite(u)) {
            next.lineTotal = (q * u).toFixed(2);
          }
        }
        return next;
      })
    );
  };

  if (loading && !invoice) {
    return (
      <div className="space-y-6">
        <div className="h-24 bg-surface-container-lowest border border-outline-variant rounded-xl animate-pulse" />
        <div className="h-96 bg-surface-container-lowest border border-outline-variant rounded-xl animate-pulse" />
      </div>
    );
  }

  if (!invoice) {
    return (
      <div className="bg-error-container border border-error/40 text-on-error-container rounded-xl p-6">
        <h2 className="text-[16px] font-semibold">Invoice Not Found</h2>
        <p className="text-[13px] mt-1">{bannerMsg?.text || 'Unable to load requested invoice.'}</p>
        <Link to="/invoices" className="inline-block mt-4 text-[13px] font-medium underline">
          Back to All Invoices
        </Link>
      </div>
    );
  }

  const parsedSub = toNumOrNull(subtotal) ?? 0;
  const parsedTax = toNumOrNull(taxAmount) ?? 0;
  const parsedDisc = toNumOrNull(discountAmount) ?? 0;
  const computedExpectedTotal = parsedSub + parsedTax - parsedDisc;
  const parsedGrand = toNumOrNull(grandTotal);
  const mathVariance = parsedGrand !== null ? parsedGrand - computedExpectedTotal : null;

  return (
    <div className="space-y-6">
      {/* Sub-header Breadcrumb & Action Bar */}
      <section className="bg-surface-container-lowest border border-outline-variant rounded-xl p-5 space-y-4">
        <nav aria-label="Breadcrumb" className="flex items-center gap-1.5 text-[12px] font-medium text-on-surface-variant">
          <Link to="/invoices" className="hover:text-primary">
            Invoices
          </Link>
          <span className="material-symbols-outlined !text-[16px]">chevron_right</span>
          <span className="text-on-surface font-semibold">
            {invoice.invoiceNumber ? `#${invoice.invoiceNumber}` : invoice.originalFilename}
          </span>
        </nav>

        <div className="flex flex-wrap items-start justify-between gap-4">
          <div className="flex flex-wrap items-center gap-3">
            <h2 className="text-[24px] font-semibold text-on-surface">
              {invoice.invoiceNumber ? `#${invoice.invoiceNumber}` : invoice.originalFilename}
            </h2>
            <StatusBadge status={invoice.status} />
            <DuplicateBadge status={invoice.duplicateStatus} />
          </div>

          <div className="flex flex-col items-start lg:items-end gap-1.5">
            <div className="flex flex-wrap items-center gap-2.5">
              <button
                type="button"
                disabled={busy}
                onClick={() => void handleSaveCorrections()}
                className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-lg bg-surface-container-lowest border border-outline-variant text-on-surface text-[13px] font-medium hover:bg-surface-container-low disabled:opacity-60"
              >
                <span className="material-symbols-outlined !text-[18px]">save</span>
                <span>Save Corrections &amp; Re-Validate</span>
              </button>
              <button
                type="button"
                disabled={busy}
                onClick={() => void handleDecision('REJECT')}
                className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-lg bg-error-container border border-error text-on-error-container text-[13px] font-medium hover:bg-error hover:text-on-error disabled:opacity-60 transition-colors"
              >
                <span className="material-symbols-outlined !text-[18px]">block</span>
                <span>Reject Invoice</span>
              </button>
              <button
                type="button"
                disabled={busy}
                onClick={() => void handleDecision('VERIFY')}
                className="inline-flex items-center gap-1.5 px-4 py-2 rounded-lg bg-primary-container text-on-primary text-[13px] font-medium hover:bg-primary disabled:opacity-60 transition-colors"
              >
                <span className="material-symbols-outlined !text-[18px]">check_circle</span>
                <span>Verify for Processing</span>
              </button>
            </div>
            <p className="text-[12px] text-on-surface-variant flex items-center gap-1">
              <span className="material-symbols-outlined !text-[15px] text-primary">info</span>
              <span>Note: Verifying approves for AP processing only and does NOT execute payment.</span>
            </p>
          </div>
        </div>

        {bannerMsg && (
          <div
            role="status"
            className={`rounded-lg p-3.5 text-[13px] border flex items-center justify-between gap-3 ${
              bannerMsg.type === 'success'
                ? 'bg-[#ECFDF5] border-[#A7F3D0] text-[#065F46]'
                : bannerMsg.type === 'info'
                ? 'bg-surface-container-low border-outline-variant text-on-surface'
                : 'bg-error-container border-error/40 text-on-error-container'
            }`}
          >
            <span>{bannerMsg.text}</span>
            <button type="button" onClick={() => setBannerMsg(null)} className="text-current opacity-70 hover:opacity-100">
              <span className="material-symbols-outlined !text-[16px]">close</span>
            </button>
          </div>
        )}
      </section>

      {/* 1. Duplicate Detection Alert Card */}
      {invoice.duplicateStatus !== 'NONE' && invoice.duplicateDetails && (
        <section
          aria-labelledby="duplicate-alert-title"
          className={`rounded-xl border p-5 space-y-3 ${
            invoice.duplicateStatus === 'POTENTIAL'
              ? 'bg-tertiary-fixed border-tertiary-fixed-dim text-on-tertiary-fixed-variant'
              : 'bg-error-container border-error text-on-error-container'
          }`}
        >
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div className="flex items-center gap-2.5">
              <span className="material-symbols-outlined !text-[22px]">warning</span>
              <h3 id="duplicate-alert-title" className="text-[16px] font-semibold">
                Duplicate Detection Alert
              </h3>
              <DuplicateBadge status={invoice.duplicateStatus} />
            </div>
            {invoice.duplicateDetails.matchedInvoiceId && (
              <Link
                to={`/invoices/${invoice.duplicateDetails.matchedInvoiceId}`}
                className="inline-flex items-center gap-1 text-[13px] font-semibold underline hover:no-underline"
              >
                <span>
                  Compare with {invoice.duplicateDetails.matchedInvoiceNumber || 'Matched Invoice'}
                </span>
                <span className="material-symbols-outlined !text-[16px]">open_in_new</span>
              </Link>
            )}
          </div>

          <p className="text-[14px]">
            {invoice.duplicateDetails.reason}{' '}
            {invoice.duplicateDetails.matchedVendorName && (
              <span className="font-semibold">
                (Matched: {invoice.duplicateDetails.matchedVendorName} • Status:{' '}
                {invoice.duplicateDetails.matchedInvoiceStatus})
              </span>
            )}
          </p>

          <div className="flex flex-wrap items-center justify-between gap-4 pt-2 border-t border-current/20">
            <div className="flex flex-wrap items-center gap-2">
              <span className="text-[11px] font-semibold uppercase">Matching Fields:</span>
              {(invoice.duplicateDetails.matchingFields ?? []).map((f) => (
                <span
                  key={f}
                  className="px-2 py-0.5 rounded bg-surface-container-lowest text-[12px] font-medium border border-current/30"
                >
                  {f}
                </span>
              ))}
            </div>
            {invoice.duplicateDetails.recommendedAction && (
              <div className="text-[13px]">
                <span className="font-semibold">Recommended Action:</span>{' '}
                {invoice.duplicateDetails.recommendedAction}
              </div>
            )}
          </div>
        </section>
      )}

      {/* Extraction Failure / Notes Warning Banner */}
      {(invoice.extractionError || invoice.extractionNotes) && (
        <section className="rounded-xl bg-tertiary-fixed border border-tertiary-fixed-dim text-on-tertiary-fixed-variant p-4 flex items-start gap-3">
          <span className="material-symbols-outlined shrink-0 mt-0.5">visibility_off</span>
          <div className="text-[13px] space-y-1">
            <div className="font-semibold">
              {invoice.extractionError ? 'Extraction Error / Incomplete Data' : 'AI Extraction Readability Notes'}
            </div>
            <div>{invoice.extractionError || invoice.extractionNotes}</div>
          </div>
        </section>
      )}

      {/* 2. Financial Validation Results Panel */}
      <section aria-labelledby="validation-results-title" className="rounded-xl bg-surface-container-lowest border border-outline-variant overflow-hidden">
        <div className="px-6 py-4 border-b border-outline-variant flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-center gap-2.5">
            <span className="material-symbols-outlined text-primary">rule</span>
            <h3 id="validation-results-title" className="text-[16px] font-semibold text-on-surface">
              Deterministic Financial Validation Results
            </h3>
          </div>
          <div className="flex items-center gap-2 text-[12px] font-medium">
            <span className="px-2.5 py-0.5 rounded-full bg-primary-fixed text-on-primary-fixed-variant tabular-nums">
              {invoice.validationPassedCount} Passed
            </span>
            <span className="px-2.5 py-0.5 rounded-full bg-tertiary-fixed text-on-tertiary-fixed-variant tabular-nums">
              {invoice.validationWarningCount} Warning
            </span>
            <span className="px-2.5 py-0.5 rounded-full bg-error-container text-on-error-container tabular-nums">
              {invoice.validationFailCount} Failed
            </span>
          </div>
        </div>

        <div className="overflow-x-auto">
          <table className="w-full text-left border-collapse">
            <thead>
              <tr className="bg-surface-container-low border-b border-outline-variant text-[11px] font-semibold text-on-surface-variant uppercase">
                <th className="py-3 px-6">Rule ID</th>
                <th className="py-3 px-4">Status</th>
                <th className="py-3 px-4">Explanation</th>
                <th className="py-3 px-4 text-right">Expected Value</th>
                <th className="py-3 px-4 text-right">Extracted Value</th>
                <th className="py-3 px-6">Recommended Action</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-outline-variant text-[13px]">
              {invoice.validationResults.length === 0 ? (
                <tr>
                  <td colSpan={6} className="py-6 px-6 text-center text-on-surface-variant">
                    No validation results recorded yet. Save fields below to trigger deterministic validation.
                  </td>
                </tr>
              ) : (
                invoice.validationResults.map((rule) => (
                  <tr key={rule.ruleId} className="hover:bg-surface-container-low/60">
                    <td className="py-3.5 px-6 font-mono font-semibold text-on-surface">{rule.ruleId}</td>
                    <td className="py-3.5 px-4">{ruleStatusBadge(rule.status)}</td>
                    <td className="py-3.5 px-4 text-on-surface">{rule.explanation}</td>
                    <td className="py-3.5 px-4 text-right tabular-nums text-on-surface">{rule.expectedValue}</td>
                    <td className="py-3.5 px-4 text-right tabular-nums font-medium text-on-surface">
                      {rule.extractedValue}
                    </td>
                    <td className="py-3.5 px-6 text-on-surface-variant">{rule.recommendedAction}</td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </section>

      {/* 3. Split-Screen Verification Layout */}
      <div className="grid grid-cols-1 xl:grid-cols-12 gap-6 items-start">
        {/* Left Column: Original Invoice Preview (5 cols) */}
        <section className="xl:col-span-5 rounded-xl bg-surface-container-lowest border border-outline-variant flex flex-col overflow-hidden xl:sticky xl:top-24">
          <div className="px-4 py-3 border-b border-outline-variant bg-surface-container-low flex items-center justify-between">
            <div className="flex items-center gap-2">
              <span className="material-symbols-outlined !text-[18px] text-primary">
                {invoice.contentType === 'application/pdf' ? 'picture_as_pdf' : 'image'}
              </span>
              <h3 className="text-[14px] font-medium text-on-surface">Original Invoice Preview</h3>
            </div>
            <div className="flex items-center gap-1.5">
              {invoice.previewAvailable && (
                <a
                  href={`/api/invoices/${invoice.id}/preview`}
                  target="_blank"
                  rel="noreferrer"
                  className="inline-flex items-center gap-1 px-2 py-1 rounded border border-outline-variant bg-surface-container-lowest text-[12px] font-medium text-primary hover:bg-surface-container-low"
                >
                  <span>Open</span>
                  <span className="material-symbols-outlined !text-[14px]">open_in_new</span>
                </a>
              )}
              {invoice.contentType !== 'application/pdf' && (
                <>
                  <button
                    type="button"
                    onClick={() => setZoom((z) => Math.max(70, z - 10))}
                    className="p-1.5 rounded hover:bg-surface-container text-on-surface-variant"
                    title="Zoom Out"
                  >
                    <span className="material-symbols-outlined !text-[18px]">zoom_out</span>
                  </button>
                  <span className="text-[12px] font-medium tabular-nums px-1.5 text-on-surface">{zoom}%</span>
                  <button
                    type="button"
                    onClick={() => setZoom((z) => Math.min(160, z + 10))}
                    className="p-1.5 rounded hover:bg-surface-container text-on-surface-variant"
                    title="Zoom In"
                  >
                    <span className="material-symbols-outlined !text-[18px]">zoom_in</span>
                  </button>
                </>
              )}
            </div>
          </div>

          <div className="p-4 bg-surface-container overflow-auto max-h-[680px] min-h-[420px]">
            {invoice.previewAvailable ? (
              invoice.contentType === 'application/pdf' ? (
                <object
                  aria-label="Original Invoice PDF Preview"
                  data={`/api/invoices/${invoice.id}/preview`}
                  type="application/pdf"
                  className="w-full h-[600px] bg-white rounded-lg border border-outline-variant"
                >
                  <div className="p-6 text-center space-y-3 bg-surface-container-lowest rounded-lg border border-outline-variant">
                    <p className="text-[13px] text-on-surface-variant">
                      Inline PDF preview is not supported in this browser view.
                    </p>
                    <a
                      href={`/api/invoices/${invoice.id}/preview`}
                      target="_blank"
                      rel="noreferrer"
                      className="inline-flex items-center gap-1.5 px-4 py-2 rounded-lg bg-primary-container text-on-primary text-[13px] font-medium"
                    >
                      <span>Open Original PDF</span>
                      <span className="material-symbols-outlined !text-[16px]">open_in_new</span>
                    </a>
                  </div>
                </object>
              ) : (
                <div className="flex justify-center">
                  <img
                    src={`/api/invoices/${invoice.id}/preview`}
                    alt={invoice.originalFilename}
                    className="max-w-full rounded-lg border border-outline-variant bg-white"
                    style={{ transform: `scale(${zoom / 100})`, transformOrigin: 'top center' }}
                  />
                </div>
              )
            ) : (
              <div className="bg-surface-container-lowest border border-outline-variant rounded-lg p-6 space-y-4">
                <div className="p-3 rounded-lg bg-surface-container-low border border-outline-variant text-[12px] text-on-surface-variant flex items-start gap-2">
                  <span className="material-symbols-outlined !text-[16px] text-primary shrink-0 mt-0.5">info</span>
                  <span>
                    Temporary in-memory file preview is no longer cached (files are processed transiently without
                    persistent object storage). Extracted document summary is shown below.
                  </span>
                </div>
                <div className="flex justify-between items-start border-b border-outline-variant pb-4">
                  <div>
                    <div className="text-[16px] font-bold text-primary">{invoice.vendorName || 'Unknown Vendor'}</div>
                    <div className="text-[13px] text-on-surface-variant mt-0.5">
                      {invoice.vendorAddress || 'No address extracted'}
                      {invoice.vendorTaxId && <div>Tax/GST: {invoice.vendorTaxId}</div>}
                    </div>
                  </div>
                  <div className="text-right tabular-nums text-[13px]">
                    <div className="font-bold text-on-surface">INVOICE</div>
                    <div>No: {invoice.invoiceNumber || '—'}</div>
                    <div>Date: {invoice.invoiceDate || '—'}</div>
                    <div>Due: {invoice.dueDate || '—'}</div>
                  </div>
                </div>
                <div className="flex justify-between font-semibold text-[14px] tabular-nums pt-2">
                  <span>Extracted Grand Total ({invoice.currency || '—'})</span>
                  <span>{formatMoney(invoice.grandTotal, invoice.currency)}</span>
                </div>
              </div>
            )}
          </div>

          <div className="px-4 py-3 bg-surface-container-low border-t border-outline-variant space-y-1 text-[12px]">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <span className="font-semibold text-on-surface truncate">{invoice.originalFilename}</span>
              <span className="text-on-surface-variant tabular-nums">
                {formatBytes(invoice.fileSizeBytes)} • {new Date(invoice.createdAt).toLocaleString()}
              </span>
            </div>
            <div className="text-[11px] text-on-surface-variant font-mono break-all">
              SHA-256: {invoice.fileSha256}
            </div>
            <div className="text-[11px] text-on-surface-variant">
              Storage Mode: <span className="font-mono">{invoice.storageMode}</span>
            </div>
          </div>
        </section>

        {/* Right Column: Editable Fields, Line Items, Summary, Review & Audit (7 cols) */}
        <div className="xl:col-span-7 space-y-6">
          {/* Editable Extracted Fields */}
          <section className="rounded-xl bg-surface-container-lowest border border-outline-variant p-6">
            <div className="flex flex-wrap items-center justify-between gap-2 mb-4">
              <h3 className="text-[16px] font-semibold text-on-surface">Extracted Invoice Fields</h3>
              {invoice.aiModel && (
                <span className="text-[12px] font-mono text-on-surface-variant">
                  Model: {invoice.aiModel}
                </span>
              )}
            </div>

            <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
              <div>
                <label className="block text-[12px] font-medium text-on-surface-variant mb-1" htmlFor="vendor-name">
                  Vendor Name
                </label>
                <input
                  id="vendor-name"
                  type="text"
                  value={vendorName}
                  onChange={(e) => setVendorName(e.target.value)}
                  className="w-full h-10 px-3 rounded-lg border border-outline-variant bg-surface-container-lowest text-[14px] text-on-surface focus:outline-none focus:ring-2 focus:ring-primary-container"
                />
              </div>

              <div>
                <label className="block text-[12px] font-medium text-on-surface-variant mb-1" htmlFor="tax-id">
                  Tax / GST ID
                </label>
                <input
                  id="tax-id"
                  type="text"
                  value={vendorTaxId}
                  onChange={(e) => setVendorTaxId(e.target.value)}
                  className="w-full h-10 px-3 rounded-lg border border-outline-variant bg-surface-container-lowest text-[14px] font-mono text-on-surface focus:outline-none focus:ring-2 focus:ring-primary-container"
                />
              </div>

              <div className="md:col-span-2">
                <label className="block text-[12px] font-medium text-on-surface-variant mb-1" htmlFor="vendor-address">
                  Vendor Address
                </label>
                <input
                  id="vendor-address"
                  type="text"
                  value={vendorAddress}
                  onChange={(e) => setVendorAddress(e.target.value)}
                  className="w-full h-10 px-3 rounded-lg border border-outline-variant bg-surface-container-lowest text-[14px] text-on-surface focus:outline-none focus:ring-2 focus:ring-primary-container"
                />
              </div>

              <div>
                <label className="block text-[12px] font-medium text-on-surface-variant mb-1" htmlFor="invoice-number">
                  Invoice Number
                </label>
                <input
                  id="invoice-number"
                  type="text"
                  value={invoiceNumber}
                  onChange={(e) => setInvoiceNumber(e.target.value)}
                  className="w-full h-10 px-3 rounded-lg border border-outline-variant bg-surface-container-lowest text-[14px] tabular-nums text-on-surface focus:outline-none focus:ring-2 focus:ring-primary-container"
                />
              </div>

              <div>
                <label className="block text-[12px] font-medium text-on-surface-variant mb-1" htmlFor="po-number">
                  PO Number
                </label>
                <input
                  id="po-number"
                  type="text"
                  value={purchaseOrderNumber}
                  onChange={(e) => setPurchaseOrderNumber(e.target.value)}
                  className="w-full h-10 px-3 rounded-lg border border-outline-variant bg-surface-container-lowest text-[14px] tabular-nums text-on-surface focus:outline-none focus:ring-2 focus:ring-primary-container"
                />
              </div>

              <div>
                <label className="block text-[12px] font-medium text-on-surface-variant mb-1" htmlFor="invoice-date">
                  Invoice Date
                </label>
                <input
                  id="invoice-date"
                  type="date"
                  value={invoiceDate}
                  onChange={(e) => setInvoiceDate(e.target.value)}
                  className="w-full h-10 px-3 rounded-lg border border-outline-variant bg-surface-container-lowest text-[14px] tabular-nums text-on-surface focus:outline-none focus:ring-2 focus:ring-primary-container"
                />
              </div>

              <div>
                <label className="block text-[12px] font-medium text-on-surface-variant mb-1" htmlFor="due-date">
                  Due Date
                </label>
                <input
                  id="due-date"
                  type="date"
                  value={dueDate}
                  onChange={(e) => setDueDate(e.target.value)}
                  className="w-full h-10 px-3 rounded-lg border border-outline-variant bg-surface-container-lowest text-[14px] tabular-nums text-on-surface focus:outline-none focus:ring-2 focus:ring-primary-container"
                />
              </div>

              <div>
                <label className="block text-[12px] font-medium text-on-surface-variant mb-1" htmlFor="currency">
                  Currency (ISO 4217)
                </label>
                <input
                  id="currency"
                  type="text"
                  placeholder="e.g., CAD, USD"
                  value={currency}
                  onChange={(e) => setCurrency(e.target.value.toUpperCase())}
                  className="w-full h-10 px-3 rounded-lg border border-outline-variant bg-surface-container-lowest text-[14px] uppercase text-on-surface focus:outline-none focus:ring-2 focus:ring-primary-container"
                />
              </div>
            </div>

            {invoice.evidenceSnippets.length > 0 && (
              <div className="mt-4 pt-4 border-t border-outline-variant">
                <div className="text-[11px] font-semibold uppercase text-on-surface-variant mb-2">
                  Extracted Evidence Snippets
                </div>
                <div className="flex flex-wrap gap-2">
                  {invoice.evidenceSnippets.map((s, idx) => (
                    <span
                      key={idx}
                      className="px-2.5 py-1 rounded bg-surface-container-low border border-outline-variant text-[12px] font-mono text-on-surface"
                    >
                      {s}
                    </span>
                  ))}
                </div>
              </div>
            )}
          </section>

          {/* Editable Line Items */}
          <section className="rounded-xl bg-surface-container-lowest border border-outline-variant overflow-hidden">
            <div className="px-6 py-4 border-b border-outline-variant flex items-center justify-between">
              <h3 className="text-[16px] font-semibold text-on-surface">Line Items</h3>
              <button
                type="button"
                onClick={() =>
                  setLineItems((prev) => [
                    ...prev,
                    { description: '', quantity: '1', unitPrice: '0.00', taxRate: '', taxAmount: '', lineTotal: '0.00' },
                  ])
                }
                className="inline-flex items-center gap-1 px-3 py-1.5 rounded-lg bg-surface-container-low border border-outline-variant text-primary text-[12px] font-medium hover:bg-surface-container"
              >
                <span className="material-symbols-outlined !text-[16px]">add</span>
                <span>Add Row</span>
              </button>
            </div>

            <div className="overflow-x-auto">
              <table className="w-full text-left border-collapse">
                <thead>
                  <tr className="bg-surface-container-low border-b border-outline-variant text-[11px] font-semibold text-on-surface-variant uppercase">
                    <th className="py-2.5 px-4">Description</th>
                    <th className="py-2.5 px-2 w-20 text-right">Qty</th>
                    <th className="py-2.5 px-2 w-28 text-right">Unit Price</th>
                    <th className="py-2.5 px-2 w-28 text-right">Line Total</th>
                    <th className="py-2.5 px-2 w-10" />
                  </tr>
                </thead>
                <tbody className="divide-y divide-outline-variant text-[13px]">
                  {lineItems.length === 0 ? (
                    <tr>
                      <td colSpan={5} className="py-6 px-4 text-center text-on-surface-variant">
                        No line items extracted. Click &quot;Add Row&quot; to enter line items manually.
                      </td>
                    </tr>
                  ) : (
                    lineItems.map((li, idx) => (
                      <tr key={idx}>
                        <td className="p-2 pl-4">
                          <input
                            type="text"
                            value={li.description}
                            onChange={(e) => updateLineItem(idx, { description: e.target.value })}
                            placeholder="Description"
                            className="w-full rounded border border-outline-variant px-2.5 py-1.5 text-[13px]"
                          />
                        </td>
                        <td className="p-2">
                          <input
                            type="number"
                            step="any"
                            value={li.quantity}
                            onChange={(e) => updateLineItem(idx, { quantity: e.target.value })}
                            className="w-full rounded border border-outline-variant px-2 py-1.5 text-[13px] text-right tabular-nums"
                          />
                        </td>
                        <td className="p-2">
                          <input
                            type="number"
                            step="any"
                            value={li.unitPrice}
                            onChange={(e) => updateLineItem(idx, { unitPrice: e.target.value })}
                            className="w-full rounded border border-outline-variant px-2 py-1.5 text-[13px] text-right tabular-nums"
                          />
                        </td>
                        <td className="p-2">
                          <input
                            type="number"
                            step="any"
                            value={li.lineTotal}
                            onChange={(e) => updateLineItem(idx, { lineTotal: e.target.value })}
                            className="w-full rounded border border-outline-variant px-2 py-1.5 text-[13px] text-right tabular-nums font-medium"
                          />
                        </td>
                        <td className="p-2 pr-3 text-center">
                          <button
                            type="button"
                            aria-label="Remove line item"
                            onClick={() => setLineItems((prev) => prev.filter((_, i) => i !== idx))}
                            className="text-on-surface-variant hover:text-error p-1"
                          >
                            <span className="material-symbols-outlined !text-[18px]">delete</span>
                          </button>
                        </td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>
          </section>

          {/* Editable Financial Summary */}
          <section className="rounded-xl bg-surface-container-lowest border border-outline-variant p-6">
            <h3 className="text-[16px] font-semibold text-on-surface mb-4">Financial Summary (Editable)</h3>
            <div className="grid grid-cols-1 sm:grid-cols-2 md:grid-cols-3 gap-4 tabular-nums">
              <div>
                <label className="block text-[12px] font-medium text-on-surface-variant mb-1" htmlFor="subtotal">
                  Subtotal
                </label>
                <input
                  id="subtotal"
                  type="number"
                  step="any"
                  value={subtotal}
                  onChange={(e) => setSubtotal(e.target.value)}
                  className="w-full h-10 px-3 rounded-lg border border-outline-variant text-[14px] text-right"
                />
              </div>
              <div>
                <label className="block text-[12px] font-medium text-on-surface-variant mb-1" htmlFor="tax-amount">
                  Tax Amount
                </label>
                <input
                  id="tax-amount"
                  type="number"
                  step="any"
                  value={taxAmount}
                  onChange={(e) => setTaxAmount(e.target.value)}
                  className="w-full h-10 px-3 rounded-lg border border-outline-variant text-[14px] text-right"
                />
              </div>
              <div>
                <label className="block text-[12px] font-medium text-on-surface-variant mb-1" htmlFor="discount-amount">
                  Discount
                </label>
                <input
                  id="discount-amount"
                  type="number"
                  step="any"
                  value={discountAmount}
                  onChange={(e) => setDiscountAmount(e.target.value)}
                  className="w-full h-10 px-3 rounded-lg border border-outline-variant text-[14px] text-right"
                />
              </div>
              <div>
                <label className="block text-[12px] font-medium text-on-surface-variant mb-1" htmlFor="tax-rate">
                  Tax Rate (%)
                </label>
                <input
                  id="tax-rate"
                  type="number"
                  step="any"
                  value={taxRate}
                  onChange={(e) => setTaxRate(e.target.value)}
                  className="w-full h-10 px-3 rounded-lg border border-outline-variant text-[14px] text-right"
                />
              </div>
              <div className="sm:col-span-2">
                <label className="block text-[12px] font-medium text-on-surface-variant mb-1" htmlFor="grand-total">
                  Grand Total
                </label>
                <input
                  id="grand-total"
                  type="number"
                  step="any"
                  value={grandTotal}
                  onChange={(e) => setGrandTotal(e.target.value)}
                  className="w-full h-10 px-3 rounded-lg border border-outline-variant text-[15px] font-semibold text-right"
                />
              </div>
            </div>

            {mathVariance !== null && Math.abs(mathVariance) > 0.05 && (
              <div className="mt-4 p-3 rounded-lg bg-error-container/50 border border-error/40 text-on-error-container text-[13px] flex justify-between items-center tabular-nums">
                <span>Discrepancy (Grand Total vs. Subtotal + Tax − Discount):</span>
                <span className="font-semibold">{mathVariance.toFixed(2)}</span>
              </div>
            )}
          </section>

          {/* Reviewer Comment */}
          <section className="rounded-xl bg-surface-container-lowest border border-outline-variant p-6 space-y-2">
            <label htmlFor="reviewer-comment" className="block text-[16px] font-semibold text-on-surface">
              Reviewer Comment / Decision Reason
            </label>
            <p className="text-[12px] text-on-surface-variant">
              Required when rejecting an invoice or verifying an invoice with flagged failures or duplicates.
            </p>
            <textarea
              id="reviewer-comment"
              rows={3}
              value={reviewComment}
              onChange={(e) => setReviewComment(e.target.value)}
              placeholder="Enter audit notes, discrepancy explanations, or department confirmation details..."
              className="w-full px-3 py-2 rounded-lg border border-outline-variant bg-surface-container-lowest text-[14px] text-on-surface focus:outline-none focus:ring-2 focus:ring-primary-container"
            />
            {invoice.reviewedAt && (
              <div className="text-[12px] text-on-surface-variant pt-1">
                Last decision recorded by <span className="font-semibold text-on-surface">{invoice.reviewedBy}</span>{' '}
                at {new Date(invoice.reviewedAt).toLocaleString()}
              </div>
            )}
          </section>

          {/* Embedded Audit History Timeline */}
          <section className="rounded-xl bg-surface-container-lowest border border-outline-variant p-6">
            <h3 className="text-[16px] font-semibold text-on-surface mb-4">Invoice Audit History</h3>
            <ol className="relative border-l border-outline-variant ml-2.5 space-y-5">
              {auditEvents.map((ev) => (
                <li key={ev.id} className="pl-6 relative">
                  <span
                    className={`absolute -left-[7px] top-1 w-3.5 h-3.5 rounded-full border-2 ${
                      ev.eventType === 'INVOICE_REJECTED' || ev.eventType === 'DUPLICATE_DETECTED' || ev.eventType === 'EXTRACTION_FAILED'
                        ? 'bg-error-container border-error'
                        : ev.eventType === 'FIELD_CORRECTED'
                        ? 'bg-tertiary-fixed border-on-tertiary-fixed-variant'
                        : 'bg-primary-fixed border-primary'
                    }`}
                  />
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <span className="text-[13px] font-semibold font-mono text-on-surface">{ev.eventType}</span>
                    <span className="text-[12px] text-on-surface-variant tabular-nums">
                      {new Date(ev.createdAt).toLocaleString()}
                    </span>
                  </div>
                  <p className="text-[13px] text-on-surface-variant mt-0.5">
                    {ev.summary}{' '}
                    <span className="text-[12px] text-on-surface font-medium">({ev.actorName})</span>
                  </p>
                </li>
              ))}
            </ol>
          </section>
        </div>
      </div>
    </div>
  );
}
