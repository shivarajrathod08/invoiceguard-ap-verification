import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api/client';
import { DuplicateBadge, StatusBadge, formatMoney } from '../components/StatusBadge';
import type { InvoiceStatus, PagedInvoicesResponse } from '../types/invoice';

const STATUS_OPTIONS: { value: '' | InvoiceStatus; label: string }[] = [
  { value: '', label: 'All' },
  { value: 'UPLOADED', label: 'Uploaded' },
  { value: 'PROCESSING', label: 'Processing' },
  { value: 'READY_FOR_REVIEW', label: 'Ready for Review' },
  { value: 'NEEDS_REVIEW', label: 'Needs Review' },
  { value: 'FAILED', label: 'Failed' },
  { value: 'VERIFIED', label: 'Verified' },
  { value: 'REJECTED', label: 'Rejected' },
];

export function InvoicesListPage() {
  const [search, setSearch] = useState('');
  const [status, setStatus] = useState<'' | InvoiceStatus>('');
  const [fromDate, setFromDate] = useState('');
  const [toDate, setToDate] = useState('');
  const [sortBy, setSortBy] = useState('createdAt');
  const [sortDir, setSortDir] = useState<'asc' | 'desc'>('desc');
  const [page, setPage] = useState(0);

  const [data, setData] = useState<PagedInvoicesResponse | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const load = async (targetPage = page) => {
    setLoading(true);
    setError(null);
    try {
      const res = await api.listInvoices({
        search: search.trim() || undefined,
        status,
        fromDate: fromDate || undefined,
        toDate: toDate || undefined,
        sortBy,
        sortDir,
        page: targetPage,
        size: 10,
      });
      setData(res);
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Failed to load invoices.');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    const timer = window.setTimeout(() => {
      void load(page);
    }, 150);
    return () => window.clearTimeout(timer);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [search, status, fromDate, toDate, sortBy, sortDir, page]);

  const toggleSort = (col: string) => {
    setPage(0);
    if (sortBy === col) {
      setSortDir((prev) => (prev === 'asc' ? 'desc' : 'asc'));
    } else {
      setSortBy(col);
      setSortDir('asc');
    }
  };

  const clearFilters = () => {
    setSearch('');
    setStatus('');
    setFromDate('');
    setToDate('');
    setPage(0);
  };

  const sortIcon = (col: string) => {
    if (sortBy !== col) return 'unfold_more';
    return sortDir === 'asc' ? 'arrow_upward' : 'arrow_downward';
  };

  const hasFilters = Boolean(search || status || fromDate || toDate);

  return (
    <div className="space-y-6">
      {/* Page Header */}
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4">
        <div>
          <h2 className="text-[28px] font-semibold tracking-tight text-on-surface">All Invoices</h2>
          <p className="text-[14px] text-on-surface-variant mt-1">
            Search, filter, and review all ingested municipal supplier invoices and validation statuses.
          </p>
        </div>
        <Link
          to="/upload"
          className="inline-flex items-center gap-2 px-4 py-2.5 rounded-lg bg-primary-container hover:bg-primary text-on-primary text-[14px] font-medium transition-colors shrink-0"
        >
          <span className="material-symbols-outlined !text-[18px]">add</span>
          <span>Upload Invoice</span>
        </Link>
      </div>

      {/* Filter Toolbar */}
      <section aria-label="Invoice Filters" className="bg-surface-container-lowest border border-outline-variant rounded-xl p-4">
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-12 gap-4 items-end">
          <div className="sm:col-span-2 lg:col-span-4">
            <label htmlFor="search-input" className="block text-[12px] font-medium text-on-surface-variant mb-1.5">
              Search
            </label>
            <div className="relative">
              <span className="material-symbols-outlined !text-[18px] text-on-surface-variant absolute left-3 top-1/2 -translate-y-1/2 pointer-events-none">
                search
              </span>
              <input
                id="search-input"
                type="text"
                value={search}
                onChange={(e) => {
                  setSearch(e.target.value);
                  setPage(0);
                }}
                placeholder="Search by vendor or invoice number..."
                className="w-full h-10 pl-9 pr-3 rounded-lg border border-outline-variant bg-surface-container-lowest text-[14px] text-on-surface placeholder:text-on-surface-variant focus:outline-none focus:ring-2 focus:ring-primary-container"
              />
            </div>
          </div>

          <div className="lg:col-span-2">
            <label htmlFor="status-filter" className="block text-[12px] font-medium text-on-surface-variant mb-1.5">
              Status
            </label>
            <select
              id="status-filter"
              value={status}
              onChange={(e) => {
                setStatus(e.target.value as '' | InvoiceStatus);
                setPage(0);
              }}
              className="w-full h-10 px-3 rounded-lg border border-outline-variant bg-surface-container-lowest text-[14px] text-on-surface focus:outline-none focus:ring-2 focus:ring-primary-container"
            >
              {STATUS_OPTIONS.map((opt) => (
                <option key={opt.label} value={opt.value}>
                  {opt.label}
                </option>
              ))}
            </select>
          </div>

          <div className="lg:col-span-2">
            <label htmlFor="from-date" className="block text-[12px] font-medium text-on-surface-variant mb-1.5">
              From Date
            </label>
            <input
              id="from-date"
              type="date"
              value={fromDate}
              onChange={(e) => {
                setFromDate(e.target.value);
                setPage(0);
              }}
              className="w-full h-10 px-3 rounded-lg border border-outline-variant bg-surface-container-lowest text-[14px] text-on-surface tabular-nums focus:outline-none focus:ring-2 focus:ring-primary-container"
            />
          </div>

          <div className="lg:col-span-2">
            <label htmlFor="to-date" className="block text-[12px] font-medium text-on-surface-variant mb-1.5">
              To Date
            </label>
            <input
              id="to-date"
              type="date"
              value={toDate}
              onChange={(e) => {
                setToDate(e.target.value);
                setPage(0);
              }}
              className="w-full h-10 px-3 rounded-lg border border-outline-variant bg-surface-container-lowest text-[14px] text-on-surface tabular-nums focus:outline-none focus:ring-2 focus:ring-primary-container"
            />
          </div>

          <div className="sm:col-span-2 lg:col-span-2 flex justify-start lg:justify-end">
            <button
              type="button"
              onClick={clearFilters}
              className="w-full lg:w-auto h-10 px-4 rounded-lg border border-outline-variant bg-surface-container-lowest hover:bg-surface-container-low text-[13px] font-medium text-on-surface whitespace-nowrap"
            >
              Clear Filters
            </button>
          </div>
        </div>
      </section>

      {error && (
        <div className="bg-error-container border border-error/40 text-on-error-container rounded-xl p-4 text-[13px]">
          {error}
        </div>
      )}

      {/* Data Table */}
      <section aria-label="Invoices Table" className="bg-surface-container-lowest border border-outline-variant rounded-xl overflow-hidden">
        <div className="overflow-x-auto">
          <table className="w-full border-collapse text-left">
            <thead>
              <tr className="bg-surface-container-low border-b border-outline-variant">
                <th className="px-4 py-3 text-[11px] font-semibold uppercase text-on-surface-variant">
                  <button type="button" onClick={() => toggleSort('vendorName')} className="inline-flex items-center gap-1 hover:text-on-surface">
                    <span>Vendor</span>
                    <span className="material-symbols-outlined !text-[16px]">{sortIcon('vendorName')}</span>
                  </button>
                </th>
                <th className="px-4 py-3 text-[11px] font-semibold uppercase text-on-surface-variant">
                  <button type="button" onClick={() => toggleSort('invoiceNumber')} className="inline-flex items-center gap-1 hover:text-on-surface">
                    <span>Invoice Number</span>
                    <span className="material-symbols-outlined !text-[16px]">{sortIcon('invoiceNumber')}</span>
                  </button>
                </th>
                <th className="px-4 py-3 text-[11px] font-semibold uppercase text-on-surface-variant">
                  <button type="button" onClick={() => toggleSort('invoiceDate')} className="inline-flex items-center gap-1 hover:text-on-surface">
                    <span>Invoice Date</span>
                    <span className="material-symbols-outlined !text-[16px]">{sortIcon('invoiceDate')}</span>
                  </button>
                </th>
                <th className="px-4 py-3 text-[11px] font-semibold uppercase text-on-surface-variant">
                  <button type="button" onClick={() => toggleSort('dueDate')} className="inline-flex items-center gap-1 hover:text-on-surface">
                    <span>Due Date</span>
                    <span className="material-symbols-outlined !text-[16px]">{sortIcon('dueDate')}</span>
                  </button>
                </th>
                <th className="px-4 py-3 text-[11px] font-semibold uppercase text-on-surface-variant text-right">
                  <button type="button" onClick={() => toggleSort('grandTotal')} className="inline-flex items-center justify-end gap-1 hover:text-on-surface ml-auto">
                    <span>Total Amount</span>
                    <span className="material-symbols-outlined !text-[16px]">{sortIcon('grandTotal')}</span>
                  </button>
                </th>
                <th className="px-4 py-3 text-[11px] font-semibold uppercase text-on-surface-variant">
                  <button type="button" onClick={() => toggleSort('status')} className="inline-flex items-center gap-1 hover:text-on-surface">
                    <span>Status</span>
                    <span className="material-symbols-outlined !text-[16px]">{sortIcon('status')}</span>
                  </button>
                </th>
                <th className="px-4 py-3 text-[11px] font-semibold uppercase text-on-surface-variant">
                  Indicators
                </th>
                <th className="px-4 py-3 text-[11px] font-semibold uppercase text-on-surface-variant text-right">
                  Action
                </th>
              </tr>
            </thead>
            <tbody className="divide-y divide-outline-variant">
              {loading && !data ? (
                <tr>
                  <td colSpan={8} className="px-4 py-8 text-center text-[13px] text-on-surface-variant">
                    Loading invoices...
                  </td>
                </tr>
              ) : !data || data.content.length === 0 ? (
                <tr>
                  <td colSpan={8} className="px-4 py-10 text-center">
                    <p className="text-[14px] font-medium text-on-surface">
                      {hasFilters
                        ? 'No invoices match your current filters.'
                        : 'No invoices have been uploaded yet.'}
                    </p>
                    <p className="text-[13px] text-on-surface-variant mt-1">
                      {hasFilters
                        ? 'Try clearing your search or adjusting the date range.'
                        : 'Upload a supplier invoice PDF or scan image to begin verification.'}
                    </p>
                    <div className="mt-4">
                      {hasFilters ? (
                        <button
                          type="button"
                          onClick={clearFilters}
                          className="px-4 py-2 rounded-lg border border-outline-variant bg-surface-container-lowest text-[13px] font-medium hover:bg-surface-container-low"
                        >
                          Reset Filters
                        </button>
                      ) : (
                        <Link
                          to="/upload"
                          className="inline-flex items-center gap-2 px-4 py-2 rounded-lg bg-primary-container text-on-primary text-[13px] font-medium hover:bg-primary"
                        >
                          Upload Invoice
                        </Link>
                      )}
                    </div>
                  </td>
                </tr>
              ) : (
                data.content.map((inv) => (
                  <tr key={inv.id} className="hover:bg-surface-container-low transition-colors">
                    <td className="px-4 py-3.5 text-[14px] font-medium text-on-surface">
                      <div>{inv.vendorName || inv.originalFilename}</div>
                      {inv.vendorName && (
                        <div className="text-[11px] text-on-surface-variant truncate max-w-[220px]">
                          {inv.originalFilename}
                        </div>
                      )}
                    </td>
                    <td className="px-4 py-3.5 text-[14px] text-on-surface tabular-nums">
                      {inv.invoiceNumber || '—'}
                    </td>
                    <td className="px-4 py-3.5 text-[14px] text-on-surface-variant tabular-nums">
                      {inv.invoiceDate || '—'}
                    </td>
                    <td className="px-4 py-3.5 text-[14px] text-on-surface-variant tabular-nums">
                      {inv.dueDate || '—'}
                    </td>
                    <td className="px-4 py-3.5 text-[14px] font-medium text-on-surface text-right tabular-nums">
                      {formatMoney(inv.grandTotal, inv.currency)}
                    </td>
                    <td className="px-4 py-3.5">
                      <StatusBadge status={inv.status} />
                    </td>
                    <td className="px-4 py-3.5">
                      <div className="flex flex-wrap items-center gap-1.5">
                        <DuplicateBadge status={inv.duplicateStatus} />
                        {inv.validationFailCount > 0 && (
                          <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded-full text-[11px] font-semibold bg-error-container text-on-error-container border border-error whitespace-nowrap">
                            <span className="material-symbols-outlined !text-[14px]">calculate</span>
                            {inv.validationFailCount} Math/Rule Fail
                          </span>
                        )}
                        {inv.validationFailCount === 0 && inv.validationWarningCount > 0 && (
                          <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded-full text-[11px] font-semibold bg-tertiary-fixed text-on-tertiary-fixed-variant border border-tertiary-fixed-dim whitespace-nowrap">
                            <span className="material-symbols-outlined !text-[14px]">warning</span>
                            {inv.validationWarningCount} Warning(s)
                          </span>
                        )}
                        {inv.duplicateStatus === 'NONE' &&
                          inv.validationFailCount === 0 &&
                          inv.validationWarningCount === 0 &&
                          inv.status !== 'FAILED' && (
                            <span className="text-[13px] text-on-surface-variant">—</span>
                          )}
                      </div>
                    </td>
                    <td className="px-4 py-3.5 text-right">
                      <Link
                        to={inv.status === 'UPLOADED' || inv.status === 'PROCESSING' ? `/processing/${inv.id}` : `/invoices/${inv.id}`}
                        className="text-[13px] font-medium text-primary-container hover:text-primary hover:underline"
                      >
                        Review
                      </Link>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>

        {/* Pagination Controls */}
        {data && data.totalElements > 0 && (
          <div className="px-6 py-4 border-t border-outline-variant flex flex-wrap items-center justify-between gap-4 bg-surface-container-low/40">
            <span className="text-[13px] text-on-surface-variant tabular-nums">
              Showing {data.page * data.size + 1}–
              {Math.min((data.page + 1) * data.size, data.totalElements)} of {data.totalElements} invoices
            </span>
            <div className="flex items-center gap-2">
              <button
                type="button"
                disabled={data.page <= 0}
                onClick={() => setPage((p) => Math.max(0, p - 1))}
                className="px-3 py-1.5 rounded-lg border border-outline-variant bg-surface-container-lowest text-[13px] font-medium disabled:opacity-50 hover:bg-surface-container-low"
              >
                Previous
              </button>
              <span className="text-[13px] font-medium text-on-surface tabular-nums px-2">
                Page {data.page + 1} of {Math.max(1, data.totalPages)}
              </span>
              <button
                type="button"
                disabled={data.page + 1 >= data.totalPages}
                onClick={() => setPage((p) => p + 1)}
                className="px-3 py-1.5 rounded-lg border border-outline-variant bg-surface-container-lowest text-[13px] font-medium disabled:opacity-50 hover:bg-surface-container-low"
              >
                Next
              </button>
            </div>
          </div>
        )}
      </section>
    </div>
  );
}
