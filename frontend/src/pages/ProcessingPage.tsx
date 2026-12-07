import { useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { api } from '../api/client';
import { StatusBadge, formatBytes } from '../components/StatusBadge';
import type { InvoiceDetail } from '../types/invoice';

export function ProcessingPage() {
  const { id } = useParams<{ id: string }>();
  const navigate = useNavigate();

  const [invoice, setInvoice] = useState<InvoiceDetail | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [retrying, setRetrying] = useState(false);

  useEffect(() => {
    if (!id) return;
    let active = true;
    let timer: number | undefined;

    const poll = async () => {
      try {
        const data = await api.getInvoice(id);
        if (!active) return;
        setInvoice(data);
        setError(null);
        if (data.status === 'UPLOADED' || data.status === 'PROCESSING') {
          timer = window.setTimeout(() => void poll(), 1000);
        }
      } catch (e) {
        if (!active) return;
        setError(e instanceof Error ? e.message : 'Unable to check processing status.');
      }
    };

    void poll();
    return () => {
      active = false;
      if (timer) window.clearTimeout(timer);
    };
  }, [id]);

  const handleRetry = async () => {
    if (!id || retrying) return;
    setRetrying(true);
    setError(null);
    try {
      const updated = await api.retryExtraction(id);
      setInvoice(updated);
      // Restart polling via navigation/refresh
      window.setTimeout(async () => {
        try {
          const fresh = await api.getInvoice(id);
          setInvoice(fresh);
        } finally {
          setRetrying(false);
        }
      }, 1000);
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Retry extraction failed.');
      setRetrying(false);
    }
  };

  if (error && !invoice) {
    return (
      <div className="max-w-3xl mx-auto bg-error-container border border-error/40 text-on-error-container rounded-xl p-6">
        <h2 className="text-[16px] font-semibold">Processing Status Unavailable</h2>
        <p className="text-[13px] mt-1">{error}</p>
        <Link to="/invoices" className="inline-block mt-4 text-[13px] font-medium underline">
          Return to All Invoices
        </Link>
      </div>
    );
  }

  if (!invoice) {
    return (
      <div className="max-w-5xl mx-auto bg-surface-container-lowest border border-outline-variant rounded-xl p-8 animate-pulse h-64" />
    );
  }

  const isFailed = invoice.status === 'FAILED';
  const isFinished =
    invoice.status === 'READY_FOR_REVIEW' ||
    invoice.status === 'NEEDS_REVIEW' ||
    invoice.status === 'VERIFIED' ||
    invoice.status === 'REJECTED';
  const isProcessing = invoice.status === 'PROCESSING';

  const currentStage = isFailed || isFinished ? 4 : isProcessing ? 2 : 1;

  return (
    <div className="max-w-6xl mx-auto space-y-6">
      <section className="flex flex-col sm:flex-row sm:items-end justify-between gap-4">
        <div>
          <h2 className="text-[28px] font-semibold tracking-tight text-on-surface">
            Invoice Processing Pipeline
          </h2>
          <p className="text-[14px] text-on-surface-variant mt-1">
            Automated document ingestion, Gemini multimodal extraction, and deterministic verification.
          </p>
        </div>
        <div className="flex items-center gap-2 text-[12px] font-medium text-on-surface-variant">
          <span className={`material-symbols-outlined !text-[18px] text-primary ${!isFinished && !isFailed ? 'animate-spin' : ''}`}>
            sync
          </span>
          <span>{isFinished ? 'Pipeline Complete' : isFailed ? 'Pipeline Halted' : 'Live Polling Active'}</span>
        </div>
      </section>

      {/* 4-Stage Pipeline Tracker */}
      <section className="bg-surface-container-lowest border border-outline-variant rounded-xl p-6">
        <div className="flex flex-wrap items-center justify-between gap-2 mb-6">
          <div>
            <h3 className="text-[16px] font-semibold text-on-surface">Submission Verification Stages</h3>
            <p className="text-[13px] text-on-surface-variant mt-0.5">
              File: {invoice.originalFilename}
            </p>
          </div>
          <StatusBadge status={invoice.status} />
        </div>

        <div className="grid grid-cols-1 md:grid-cols-4 gap-4">
          {/* Stage 1 */}
          <div className="p-4 rounded-lg bg-surface-container-low/60 border border-outline-variant">
            <div className="flex items-center justify-between mb-3">
              <div className="w-8 h-8 rounded-full bg-primary-container text-on-primary flex items-center justify-center">
                <span className="material-symbols-outlined !text-[18px]" style={{ fontVariationSettings: "'FILL' 1" }}>
                  check_circle
                </span>
              </div>
              <span className="text-[11px] font-semibold text-primary uppercase">Completed</span>
            </div>
            <h4 className="text-[14px] font-semibold text-on-surface">1. Uploaded</h4>
            <p className="text-[13px] text-on-surface-variant mt-1">SHA-256 checksum &amp; file validation passed</p>
          </div>

          {/* Stage 2 */}
          <div
            className={`p-4 rounded-lg ${
              currentStage === 2
                ? 'bg-surface-container-lowest border-2 border-primary-container'
                : currentStage > 2
                ? 'bg-surface-container-low/60 border border-outline-variant'
                : 'bg-surface border border-outline-variant opacity-75'
            }`}
          >
            <div className="flex items-center justify-between mb-3">
              <div
                className={`w-8 h-8 rounded-full flex items-center justify-center ${
                  isFailed
                    ? 'bg-error-container text-on-error-container'
                    : currentStage > 2
                    ? 'bg-primary-container text-on-primary'
                    : 'bg-primary-fixed text-primary-container'
                }`}
              >
                <span className={`material-symbols-outlined !text-[18px] ${currentStage === 2 ? 'animate-spin' : ''}`}>
                  {isFailed ? 'error' : currentStage > 2 ? 'check_circle' : 'progress_activity'}
                </span>
              </div>
              <span className="text-[11px] font-semibold uppercase text-primary">
                {isFailed ? 'Failed' : currentStage > 2 ? 'Completed' : currentStage === 2 ? 'Active' : 'Pending'}
              </span>
            </div>
            <h4 className="text-[14px] font-semibold text-on-surface">2. AI Extraction</h4>
            <p className="text-[13px] text-on-surface-variant mt-1">Gemini structured JSON extraction</p>
          </div>

          {/* Stage 3 */}
          <div
            className={`p-4 rounded-lg ${
              isFinished
                ? 'bg-surface-container-low/60 border border-outline-variant'
                : 'bg-surface border border-outline-variant opacity-75'
            }`}
          >
            <div className="flex items-center justify-between mb-3">
              <div
                className={`w-8 h-8 rounded-full flex items-center justify-center ${
                  isFinished ? 'bg-primary-container text-on-primary' : 'bg-surface-container-high text-on-surface-variant'
                }`}
              >
                <span className="material-symbols-outlined !text-[18px]">
                  {isFinished ? 'check_circle' : 'fact_check'}
                </span>
              </div>
              <span className="text-[11px] font-semibold uppercase text-on-surface-variant">
                {isFinished ? 'Completed' : isFailed ? 'Skipped' : 'Pending'}
              </span>
            </div>
            <h4 className="text-[14px] font-semibold text-on-surface">3. Validating</h4>
            <p className="text-[13px] text-on-surface-variant mt-1">
              BigDecimal math &amp; 3-layer duplicate check
            </p>
          </div>

          {/* Stage 4 */}
          <div
            className={`p-4 rounded-lg ${
              isFinished
                ? 'bg-surface-container-lowest border-2 border-primary-container'
                : isFailed
                ? 'bg-error-container/30 border-2 border-error'
                : 'bg-surface border border-outline-variant opacity-75'
            }`}
          >
            <div className="flex items-center justify-between mb-3">
              <div
                className={`w-8 h-8 rounded-full flex items-center justify-center ${
                  isFailed
                    ? 'bg-error text-on-error'
                    : isFinished
                    ? 'bg-primary-container text-on-primary'
                    : 'bg-surface-container-high text-on-surface-variant'
                }`}
              >
                <span className="material-symbols-outlined !text-[18px]">
                  {isFailed ? 'warning' : 'assignment_turned_in'}
                </span>
              </div>
              <span className="text-[11px] font-semibold uppercase text-on-surface-variant">
                {isFailed ? 'Action Required' : isFinished ? 'Ready' : 'Pending'}
              </span>
            </div>
            <h4 className="text-[14px] font-semibold text-on-surface">4. Review Gate</h4>
            <p className="text-[13px] text-on-surface-variant mt-1">Clerk inspection &amp; audit decision</p>
          </div>
        </div>
      </section>

      {/* Details / Failure Card */}
      <section className="grid grid-cols-1 lg:grid-cols-2 gap-6">
        <div className="bg-surface-container-lowest border border-outline-variant rounded-xl p-6 space-y-5">
          <div className="flex items-start justify-between gap-4">
            <div className="flex items-center gap-3">
              <div className="w-10 h-10 rounded-lg bg-primary-fixed flex items-center justify-center text-primary">
                <span className="material-symbols-outlined !text-[22px]">description</span>
              </div>
              <div>
                <h3 className="text-[16px] font-semibold text-on-surface">Document &amp; Extraction Telemetry</h3>
                <p className="text-[13px] text-on-surface-variant">Checksum &amp; runtime processing metadata</p>
              </div>
            </div>
            <StatusBadge status={invoice.status} />
          </div>

          <div className="bg-surface rounded-lg border border-outline-variant p-4">
            <dl className="grid grid-cols-1 sm:grid-cols-2 gap-y-3 gap-x-4">
              <div>
                <dt className="text-[11px] font-semibold uppercase text-on-surface-variant">Filename</dt>
                <dd className="text-[14px] font-medium text-on-surface mt-0.5 truncate">{invoice.originalFilename}</dd>
              </div>
              <div>
                <dt className="text-[11px] font-semibold uppercase text-on-surface-variant">File Size</dt>
                <dd className="text-[14px] text-on-surface mt-0.5 tabular-nums">{formatBytes(invoice.fileSizeBytes)}</dd>
              </div>
              <div>
                <dt className="text-[11px] font-semibold uppercase text-on-surface-variant">SHA-256 Prefix</dt>
                <dd className="text-[13px] font-mono text-on-surface mt-0.5">{invoice.fileSha256.slice(0, 16)}...</dd>
              </div>
              <div>
                <dt className="text-[11px] font-semibold uppercase text-on-surface-variant">Uploaded By</dt>
                <dd className="text-[14px] text-on-surface mt-0.5">{invoice.uploadedBy || 'AP Clerk'}</dd>
              </div>
            </dl>
          </div>

          {!isFailed && !isFinished && (
            <div>
              <div className="flex items-center justify-between mb-2 text-[12px]">
                <span className="font-medium text-on-surface">
                  {isProcessing ? 'Calling Gemini multimodal schema extractor...' : 'Queued in pipeline...'}
                </span>
                <span className="text-on-surface-variant">Please wait</span>
              </div>
              <div className="w-full h-2 bg-surface-container-high rounded-full overflow-hidden">
                <div
                  className="h-full bg-primary-container rounded-full transition-all duration-500 animate-pulse"
                  style={{ width: isProcessing ? '68%' : '25%' }}
                />
              </div>
            </div>
          )}

          {isFinished && (
            <div className="pt-2 flex flex-wrap items-center justify-between gap-3 border-t border-outline-variant">
              <span className="text-[13px] text-on-surface-variant">
                {invoice.validationPassedCount} passed, {invoice.validationWarningCount} warning(s),{' '}
                {invoice.validationFailCount} failed.
              </span>
              <button
                type="button"
                onClick={() => navigate(`/invoices/${invoice.id}`)}
                className="inline-flex items-center gap-2 px-4 py-2 rounded-lg bg-primary-container hover:bg-primary text-on-primary text-[14px] font-medium transition-colors"
              >
                <span>Open Review Workspace</span>
                <span className="material-symbols-outlined !text-[18px]">arrow_forward</span>
              </button>
            </div>
          )}
        </div>

        {/* Failure / Recovery Card */}
        <div className="bg-surface-container-lowest border border-outline-variant rounded-xl p-6 flex flex-col justify-between space-y-5">
          {isFailed ? (
            <>
              <div className="space-y-4">
                <div className="flex items-start justify-between gap-4">
                  <div className="flex items-center gap-3">
                    <div className="w-10 h-10 rounded-lg bg-error-container flex items-center justify-center text-on-error-container">
                      <span className="material-symbols-outlined !text-[22px]">warning</span>
                    </div>
                    <div>
                      <h3 className="text-[16px] font-semibold text-on-surface">Extraction Failed — Action Required</h3>
                      <p className="text-[13px] text-on-surface-variant">Retry extraction or enter fields manually</p>
                    </div>
                  </div>
                </div>
                <div className="bg-error-container/50 border border-error/30 rounded-lg p-4">
                  <div className="flex items-start gap-3">
                    <span className="material-symbols-outlined text-on-error-container shrink-0 mt-0.5">error</span>
                    <div className="text-[13px] text-on-error-container">
                      <p className="font-semibold">Extraction Exception</p>
                      <p className="mt-1">{invoice.extractionError || 'AI extraction failed.'}</p>
                    </div>
                  </div>
                </div>
                {error && <p className="text-[13px] text-error">{error}</p>}
              </div>
              <div className="flex flex-wrap items-center gap-3 pt-4 border-t border-outline-variant">
                <button
                  type="button"
                  disabled={retrying}
                  onClick={() => void handleRetry()}
                  className="inline-flex items-center gap-2 px-4 py-2 rounded-lg bg-primary-container hover:bg-primary text-on-primary text-[14px] font-medium disabled:opacity-60"
                >
                  <span className="material-symbols-outlined !text-[18px]">refresh</span>
                  <span>{retrying ? 'Retrying...' : 'Retry Extraction'}</span>
                </button>
                <Link
                  to={`/invoices/${invoice.id}`}
                  className="inline-flex items-center gap-2 px-4 py-2 rounded-lg bg-surface-container-lowest hover:bg-surface-container-low border border-outline-variant text-on-surface text-[14px] font-medium"
                >
                  <span className="material-symbols-outlined !text-[18px]">edit_note</span>
                  <span>Proceed to Manual Entry</span>
                </Link>
              </div>
            </>
          ) : (
            <div className="space-y-3">
              <h3 className="text-[16px] font-semibold text-on-surface">Verification Guardrails</h3>
              <p className="text-[13px] text-on-surface-variant">
                InvoiceGuard enforces deterministic separation of duties:
              </p>
              <ul className="space-y-2 text-[13px] text-on-surface-variant list-disc pl-5">
                <li>Gemini proposes structured fields only — it never approves totals or authorizes payment.</li>
                <li>All arithmetic (`Qty × Unit Price`, line sums, tax &amp; grand total) is audited in Java with BigDecimal.</li>
                <li>SHA-256 and normalized vendor + invoice # uniqueness are enforced at the PostgreSQL layer.</li>
              </ul>
            </div>
          )}
        </div>
      </section>
    </div>
  );
}
