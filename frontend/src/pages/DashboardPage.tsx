import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api/client';
import { DuplicateBadge, StatusBadge, formatMoney } from '../components/StatusBadge';
import type { DashboardSummary, InvoiceStatus, InvoiceSummary } from '../types/invoice';

const STATUS_BAR_CONFIG: {
  key: InvoiceStatus;
  label: string;
  barClass: string;
  dotClass: string;
}[] = [
  { key: 'VERIFIED', label: 'Verified', barClass: 'bg-primary-container', dotClass: 'bg-primary-container' },
  { key: 'READY_FOR_REVIEW', label: 'Ready for Review', barClass: 'bg-surface-tint', dotClass: 'bg-surface-tint' },
  { key: 'NEEDS_REVIEW', label: 'Needs Review', barClass: 'bg-tertiary-container', dotClass: 'bg-tertiary-container' },
  { key: 'PROCESSING', label: 'Processing', barClass: 'bg-secondary', dotClass: 'bg-secondary' },
  { key: 'UPLOADED', label: 'Uploaded', barClass: 'bg-primary-fixed-dim', dotClass: 'bg-primary-fixed-dim' },
  { key: 'REJECTED', label: 'Rejected', barClass: 'bg-error', dotClass: 'bg-error' },
  { key: 'FAILED', label: 'Failed', barClass: 'bg-on-error-container', dotClass: 'bg-on-error-container' },
];

function relativeTime(iso: string): string {
  const diffSec = Math.max(0, Math.floor((Date.now() - new Date(iso).getTime()) / 1000));
  if (diffSec < 60) return 'just now';
  if (diffSec < 3600) return `${Math.floor(diffSec / 60)}m ago`;
  if (diffSec < 86400) return `${Math.floor(diffSec / 3600)}h ago`;
  return new Date(iso).toLocaleDateString();
}

function getRiskLabel(inv: InvoiceSummary): { label: string; icon: string; tone: 'error' | 'warn' } {
  if (inv.duplicateStatus === 'EXACT_FILE' || inv.duplicateStatus === 'EXACT_IDENTITY') {
    return { label: 'Duplicate Invoice #', icon: 'content_copy', tone: 'error' };
  }
  if (inv.duplicateStatus === 'POTENTIAL') {
    return { label: 'Potential Duplicate', icon: 'content_copy', tone: 'error' };
  }
  if (inv.status === 'FAILED') {
    return { label: 'Extraction Failed', icon: 'error', tone: 'error' };
  }
  if (inv.validationFailCount > 0) {
    return { label: `${inv.validationFailCount} Validation Failure(s)`, icon: 'warning', tone: 'error' };
  }
  return { label: `${inv.validationWarningCount} Validation Warning(s)`, icon: 'warning', tone: 'warn' };
}

export function DashboardPage() {
  const [summary, setSummary] = useState<DashboardSummary | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const load = async () => {
    setLoading(true);
    setError(null);
    try {
      const data = await api.getDashboardSummary();
      setSummary(data);
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Failed to load dashboard metrics.');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    void load();
  }, []);

  if (loading && !summary) {
    return (
      <div className="space-y-6">
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-5 gap-4">
          {Array.from({ length: 5 }).map((_, idx) => (
            <div
              key={idx}
              className="h-32 bg-surface-container-lowest border border-outline-variant rounded-xl p-5 animate-pulse"
            />
          ))}
        </div>
        <div className="h-64 bg-surface-container-lowest border border-outline-variant rounded-xl animate-pulse" />
      </div>
    );
  }

  if (error && !summary) {
    return (
      <div className="bg-error-container border border-error/40 text-on-error-container rounded-xl p-6 flex items-center justify-between gap-4">
        <div className="flex items-center gap-3">
          <span className="material-symbols-outlined">error</span>
          <div>
            <div className="font-semibold text-[15px]">Unable to load dashboard</div>
            <div className="text-[13px]">{error}</div>
          </div>
        </div>
        <button
          type="button"
          onClick={() => void load()}
          className="px-4 py-2 rounded-lg bg-surface-container-lowest border border-error text-[13px] font-medium hover:bg-surface-container-low"
        >
          Retry
        </button>
      </div>
    );
  }

  const data = summary!;
  const total = data.totalInvoicesReceived;

  return (
    <div className="space-y-6">
      {/* Five KPI Metric Cards */}
      <section aria-label="Key Performance Indicators" className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-5 gap-4">
        <div className="bg-surface-container-lowest border border-outline-variant rounded-xl p-5 flex flex-col justify-between">
          <div className="flex items-center justify-between mb-3">
            <span className="text-[12px] font-medium text-on-surface-variant">Total Invoices Received</span>
            <span className="material-symbols-outlined text-on-surface-variant">inbox</span>
          </div>
          <div className="text-[32px] font-semibold leading-10 tracking-tight text-on-surface tabular-nums">
            {data.totalInvoicesReceived}
          </div>
          <div className="mt-2 text-[13px] text-on-surface-variant">All ingested submissions</div>
        </div>

        <div className="bg-surface-container-lowest border border-outline-variant rounded-xl p-5 flex flex-col justify-between">
          <div className="flex items-center justify-between mb-3">
            <span className="text-[12px] font-medium text-on-surface-variant">Awaiting Review</span>
            <span className="material-symbols-outlined text-primary">pending_actions</span>
          </div>
          <div className="text-[32px] font-semibold leading-10 tracking-tight text-on-surface tabular-nums">
            {data.awaitingReview}
          </div>
          <div className="mt-2 text-[13px] text-on-surface-variant">Ready or flagged for clerk sign-off</div>
        </div>

        <div className="bg-surface-container-lowest border border-outline-variant rounded-xl p-5 flex flex-col justify-between">
          <div className="flex items-center justify-between mb-3">
            <span className="text-[12px] font-medium text-on-surface-variant">Flagged Duplicates</span>
            <span className="material-symbols-outlined text-error">content_copy</span>
          </div>
          <div className="text-[32px] font-semibold leading-10 tracking-tight text-error tabular-nums">
            {data.flaggedDuplicates}
          </div>
          <div className="mt-2 text-[13px] text-on-error-container">Requires immediate check</div>
        </div>

        <div className="bg-surface-container-lowest border border-outline-variant rounded-xl p-5 flex flex-col justify-between">
          <div className="flex items-center justify-between mb-3">
            <span className="text-[12px] font-medium text-on-surface-variant">Validation Issues</span>
            <span className="material-symbols-outlined text-tertiary">warning</span>
          </div>
          <div className="text-[32px] font-semibold leading-10 tracking-tight text-tertiary tabular-nums">
            {data.validationIssues}
          </div>
          <div className="mt-2 text-[13px] text-on-tertiary-fixed-variant">Math, tax, or missing field flags</div>
        </div>

        <div className="bg-surface-container-lowest border border-outline-variant rounded-xl p-5 flex flex-col justify-between">
          <div className="flex items-center justify-between mb-3">
            <span className="text-[12px] font-medium text-on-surface-variant">Verified Invoices</span>
            <span className="material-symbols-outlined text-primary-container">check_circle</span>
          </div>
          <div className="text-[32px] font-semibold leading-10 tracking-tight text-on-surface tabular-nums">
            {data.verifiedInvoices}
          </div>
          <div className="mt-2 text-[13px] text-on-surface-variant">
            Verified for further processing, not paid
          </div>
        </div>
      </section>

      {/* Empty State CTA when no invoices yet */}
      {total === 0 && (
        <section className="bg-surface-container-lowest border border-outline-variant rounded-xl p-10 text-center space-y-4">
          <div className="w-12 h-12 rounded-full bg-surface-container-low border border-outline-variant flex items-center justify-center text-primary-container mx-auto">
            <span className="material-symbols-outlined !text-[26px]">upload_file</span>
          </div>
          <div>
            <h2 className="text-[18px] font-semibold text-on-surface">No supplier invoices ingested yet</h2>
            <p className="text-[14px] text-on-surface-variant mt-1 max-w-xl mx-auto">
              Upload a PDF, PNG, or JPG supplier invoice to run Gemini structured extraction, deterministic
              BigDecimal financial checks, and 3-layer duplicate detection.
            </p>
          </div>
          <div>
            <Link
              to="/upload"
              className="inline-flex items-center gap-2 px-5 py-2.5 rounded-lg bg-primary-container text-on-primary text-[14px] font-medium hover:bg-primary transition-colors"
            >
              <span className="material-symbols-outlined !text-[18px]">upload_file</span>
              <span>Upload Your First Invoice</span>
            </Link>
          </div>
        </section>
      )}

      {/* Middle Row: Status Distribution & Recent Activity */}
      <section className="grid grid-cols-1 lg:grid-cols-12 gap-6">
        <div className="lg:col-span-7 bg-surface-container-lowest border border-outline-variant rounded-xl p-6 flex flex-col justify-between">
          <div>
            <div className="flex items-center justify-between mb-1">
              <h2 className="text-[16px] font-semibold text-on-surface">Invoice Status Distribution</h2>
              <span className="text-[12px] font-medium text-on-surface-variant tabular-nums">
                Total: {total}
              </span>
            </div>
            <p className="text-[13px] text-on-surface-variant mb-6">
              Real-time pipeline breakdown across all verification stages
            </p>

            {/* Stacked Progress Bar */}
            <div
              aria-label="Invoice status distribution bar"
              role="img"
              className="w-full h-4 rounded-full overflow-hidden flex bg-surface-container-low border border-outline-variant mb-6"
            >
              {total > 0 &&
                STATUS_BAR_CONFIG.map((seg) => {
                  const count = data.statusDistribution[seg.key] ?? 0;
                  if (count === 0) return null;
                  const pct = (count / total) * 100;
                  return (
                    <div
                      key={seg.key}
                      className={`${seg.barClass} h-full transition-all duration-300`}
                      style={{ width: `${pct}%` }}
                      title={`${seg.label}: ${count}`}
                    />
                  );
                })}
            </div>

            <div className="grid grid-cols-2 sm:grid-cols-3 gap-y-4 gap-x-6 pt-3 border-t border-outline-variant">
              {STATUS_BAR_CONFIG.map((seg) => (
                <div key={seg.key} className="flex items-center justify-between">
                  <div className="flex items-center gap-2">
                    <span className={`w-2.5 h-2.5 rounded-full ${seg.dotClass}`} />
                    <span className="text-[13px] text-on-surface">{seg.label}</span>
                  </div>
                  <span className="text-[14px] font-semibold text-on-surface tabular-nums">
                    {data.statusDistribution[seg.key] ?? 0}
                  </span>
                </div>
              ))}
            </div>
          </div>
        </div>

        <div className="lg:col-span-5 bg-surface-container-lowest border border-outline-variant rounded-xl p-6">
          <div className="flex items-center justify-between mb-4">
            <h2 className="text-[16px] font-semibold text-on-surface">Recent Invoice Activity</h2>
            <Link to="/audit" className="text-[12px] font-medium text-primary hover:underline">
              View Audit Log
            </Link>
          </div>
          {data.recentActivity.length === 0 ? (
            <p className="text-[13px] text-on-surface-variant py-6 text-center">
              Recent invoice submissions will appear here.
            </p>
          ) : (
            <ul className="divide-y divide-outline-variant">
              {data.recentActivity.slice(0, 5).map((inv) => (
                <li key={inv.id} className="py-3 flex items-center justify-between gap-3">
                  <Link to={`/invoices/${inv.id}`} className="min-w-0 flex-1 hover:opacity-80">
                    <p className="text-[14px] font-medium text-on-surface truncate">
                      {inv.vendorName || inv.originalFilename}
                    </p>
                    <p className="text-[13px] text-on-surface-variant tabular-nums">
                      {inv.invoiceNumber || 'No Invoice #'} • {relativeTime(inv.createdAt)}
                    </p>
                  </Link>
                  <div className="flex items-center gap-1.5 shrink-0">
                    <DuplicateBadge status={inv.duplicateStatus} />
                    <StatusBadge status={inv.status} />
                  </div>
                </li>
              ))}
            </ul>
          )}
        </div>
      </section>

      {/* Priority Review Queue Table */}
      <section className="bg-surface-container-lowest border border-outline-variant rounded-xl overflow-hidden">
        <div className="px-6 py-4 border-b border-outline-variant flex flex-wrap items-center justify-between gap-4">
          <div>
            <h2 className="text-[16px] font-semibold text-on-surface">Priority Review Queue</h2>
            <p className="text-[13px] text-on-surface-variant">
              Invoices flagged for duplicate detection, extraction failures, or validation mismatches requiring clerk attention
            </p>
          </div>
          <Link to="/invoices" className="text-[12px] font-medium text-primary hover:underline">
            View All Invoices
          </Link>
        </div>

        <div className="overflow-x-auto">
          <table className="w-full text-left border-collapse">
            <thead>
              <tr className="bg-surface-container-low border-b border-outline-variant">
                <th className="px-6 py-3 text-[11px] font-semibold uppercase tracking-wider text-on-surface-variant">
                  Vendor
                </th>
                <th className="px-6 py-3 text-[11px] font-semibold uppercase tracking-wider text-on-surface-variant">
                  Invoice #
                </th>
                <th className="px-6 py-3 text-[11px] font-semibold uppercase tracking-wider text-on-surface-variant">
                  Invoice Date
                </th>
                <th className="px-6 py-3 text-[11px] font-semibold uppercase tracking-wider text-on-surface-variant text-right">
                  Amount
                </th>
                <th className="px-6 py-3 text-[11px] font-semibold uppercase tracking-wider text-on-surface-variant">
                  Risk / Alert Reason
                </th>
                <th className="px-6 py-3 text-[11px] font-semibold uppercase tracking-wider text-on-surface-variant">
                  Status
                </th>
                <th className="px-6 py-3 text-[11px] font-semibold uppercase tracking-wider text-on-surface-variant text-right">
                  Action
                </th>
              </tr>
            </thead>
            <tbody className="divide-y divide-outline-variant">
              {data.priorityQueue.length === 0 ? (
                <tr>
                  <td colSpan={7} className="px-6 py-8 text-center text-[13px] text-on-surface-variant">
                    No flagged items in the priority review queue.
                  </td>
                </tr>
              ) : (
                data.priorityQueue.map((inv) => {
                  const risk = getRiskLabel(inv);
                  return (
                    <tr key={inv.id} className="hover:bg-surface-container-low transition-colors">
                      <td className="px-6 py-4 text-[14px] font-medium text-on-surface">
                        {inv.vendorName || inv.originalFilename}
                      </td>
                      <td className="px-6 py-4 text-[14px] text-on-surface-variant tabular-nums">
                        {inv.invoiceNumber || '—'}
                      </td>
                      <td className="px-6 py-4 text-[14px] text-on-surface-variant tabular-nums">
                        {inv.invoiceDate || '—'}
                      </td>
                      <td className="px-6 py-4 text-[14px] font-medium text-on-surface text-right tabular-nums">
                        {formatMoney(inv.grandTotal, inv.currency)}
                      </td>
                      <td className="px-6 py-4">
                        <span
                          className={`inline-flex items-center gap-1.5 px-2.5 py-0.5 rounded-full border text-[11px] font-semibold ${
                            risk.tone === 'error'
                              ? 'bg-error-container text-on-error-container border-error'
                              : 'bg-tertiary-fixed text-on-tertiary-fixed-variant border-tertiary-fixed-dim'
                          }`}
                        >
                          <span className="material-symbols-outlined !text-[14px]">{risk.icon}</span>
                          {risk.label}
                        </span>
                      </td>
                      <td className="px-6 py-4">
                        <StatusBadge status={inv.status} />
                      </td>
                      <td className="px-6 py-4 text-right">
                        <Link
                          to={`/invoices/${inv.id}`}
                          className="inline-block px-3 py-1.5 rounded-lg border border-outline-variant bg-surface-container-lowest text-on-surface text-[12px] font-medium hover:bg-surface-container-low transition-colors"
                        >
                          Review
                        </Link>
                      </td>
                    </tr>
                  );
                })
              )}
            </tbody>
          </table>
        </div>
      </section>
    </div>
  );
}
