import { Fragment, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api/client';
import type { AuditEvent, AuditEventType, PagedAuditResponse } from '../types/invoice';

const EVENT_TYPES: ('' | AuditEventType)[] = [
  '',
  'INVOICE_UPLOADED',
  'EXTRACTION_STARTED',
  'EXTRACTION_COMPLETED',
  'EXTRACTION_FAILED',
  'VALIDATION_COMPLETED',
  'DUPLICATE_DETECTED',
  'FIELD_CORRECTED',
  'INVOICE_VERIFIED',
  'INVOICE_REJECTED',
];

function eventBadgeClasses(type: AuditEventType): string {
  switch (type) {
    case 'INVOICE_VERIFIED':
      return 'bg-[#ECFDF5] text-[#065F46] border-[#A7F3D0]';
    case 'INVOICE_REJECTED':
    case 'EXTRACTION_FAILED':
    case 'DUPLICATE_DETECTED':
      return 'bg-error-container text-on-error-container border-error/40';
    case 'FIELD_CORRECTED':
      return 'bg-tertiary-fixed text-on-tertiary-fixed-variant border-tertiary-fixed-dim';
    case 'EXTRACTION_COMPLETED':
    case 'VALIDATION_COMPLETED':
      return 'bg-primary-fixed text-primary border-primary-fixed-dim';
    default:
      return 'bg-surface-container text-on-surface-variant border-outline-variant';
  }
}

export function AuditLogPage() {
  const [search, setSearch] = useState('');
  const [eventType, setEventType] = useState<'' | AuditEventType>('');
  const [actorType, setActorType] = useState<'' | 'SYSTEM' | 'CLERK'>('');
  const [page, setPage] = useState(0);
  const [expandedId, setExpandedId] = useState<string | null>(null);

  const [data, setData] = useState<PagedAuditResponse | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    const timer = window.setTimeout(async () => {
      setLoading(true);
      setError(null);
      try {
        const res = await api.searchAuditLog({
          search: search.trim() || undefined,
          eventType,
          actorType,
          page,
          size: 25,
        });
        setData(res);
      } catch (e) {
        setError(e instanceof Error ? e.message : 'Failed to load audit log.');
      } finally {
        setLoading(false);
      }
    }, 150);
    return () => window.clearTimeout(timer);
  }, [search, eventType, actorType, page]);

  const exportCsv = () => {
    if (!data || data.content.length === 0) return;
    const headers = ['Timestamp', 'EventType', 'InvoiceId', 'InvoiceNumber', 'Vendor', 'ActorType', 'ActorName', 'Summary'];
    const rows = data.content.map((ev: AuditEvent) =>
      [
        ev.createdAt,
        ev.eventType,
        ev.invoiceId,
        ev.invoiceNumber ?? '',
        ev.vendorName ?? ev.originalFilename ?? '',
        ev.actorType,
        ev.actorName,
        ev.summary,
      ]
        .map((v) => `"${String(v).replace(/"/g, '""')}"`)
        .join(',')
    );
    const csv = [headers.join(','), ...rows].join('\n');
    const blob = new Blob([csv], { type: 'text/csv;charset=utf-8;' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `invoiceguard-audit-log-page-${page + 1}.csv`;
    a.click();
    URL.revokeObjectURL(url);
  };

  return (
    <div className="space-y-6">
      {/* Page Header */}
      <section className="flex flex-col lg:flex-row lg:items-end justify-between gap-4">
        <div className="space-y-1.5 max-w-3xl">
          <h2 className="text-[28px] font-semibold tracking-tight text-on-surface">
            Immutable Audit Trail
          </h2>
          <p className="text-[14px] text-on-surface-variant">
            Complete chronological record of document uploads, AI extraction, validation rules, duplicate
            checks, field corrections, and clerk review decisions.
          </p>
        </div>
        <button
          type="button"
          onClick={exportCsv}
          disabled={!data || data.content.length === 0}
          className="inline-flex items-center gap-2 px-3.5 py-2 rounded-lg text-[14px] font-medium bg-surface-container-lowest text-on-surface border border-outline-variant hover:bg-surface-container-low disabled:opacity-50 shrink-0"
        >
          <span className="material-symbols-outlined !text-[18px] text-on-surface-variant">download</span>
          <span>Export CSV</span>
        </button>
      </section>

      {/* Filter Bar */}
      <section className="bg-surface-container-lowest border border-outline-variant rounded-xl p-4 flex flex-col md:flex-row items-stretch md:items-center gap-3">
        <div className="relative flex-1 min-w-[240px]">
          <span className="material-symbols-outlined !text-[18px] text-on-surface-variant absolute left-3 top-1/2 -translate-y-1/2 pointer-events-none">
            search
          </span>
          <input
            type="text"
            value={search}
            onChange={(e) => {
              setSearch(e.target.value);
              setPage(0);
            }}
            placeholder="Search by Invoice # or Vendor..."
            className="w-full h-10 pl-9 pr-3 rounded-lg bg-surface-container-lowest border border-outline-variant text-[14px] text-on-surface placeholder:text-on-surface-variant focus:outline-none focus:ring-2 focus:ring-primary-container"
          />
        </div>

        <div className="w-full md:w-64">
          <select
            aria-label="Filter by event type"
            value={eventType}
            onChange={(e) => {
              setEventType(e.target.value as '' | AuditEventType);
              setPage(0);
            }}
            className="w-full h-10 px-3 rounded-lg bg-surface-container-lowest border border-outline-variant text-[14px] text-on-surface focus:outline-none focus:ring-2 focus:ring-primary-container"
          >
            {EVENT_TYPES.map((t) => (
              <option key={t || 'ALL'} value={t}>
                {t || 'All Events'}
              </option>
            ))}
          </select>
        </div>

        <div className="w-full md:w-44">
          <select
            aria-label="Filter by actor"
            value={actorType}
            onChange={(e) => {
              setActorType(e.target.value as '' | 'SYSTEM' | 'CLERK');
              setPage(0);
            }}
            className="w-full h-10 px-3 rounded-lg bg-surface-container-lowest border border-outline-variant text-[14px] text-on-surface focus:outline-none focus:ring-2 focus:ring-primary-container"
          >
            <option value="">All Actors</option>
            <option value="SYSTEM">System</option>
            <option value="CLERK">Clerk</option>
          </select>
        </div>
      </section>

      {error && (
        <div className="bg-error-container border border-error/40 text-on-error-container rounded-xl p-4 text-[13px]">
          {error}
        </div>
      )}

      {/* Chronological Table */}
      <section className="bg-surface-container-lowest border border-outline-variant rounded-xl overflow-hidden">
        <div className="overflow-x-auto">
          <table className="w-full text-left border-collapse">
            <thead>
              <tr className="bg-surface-container-low border-b border-outline-variant">
                <th className="py-3 px-3 text-[11px] font-semibold uppercase text-on-surface-variant whitespace-nowrap">
                  Timestamp
                </th>
                <th className="py-3 px-3 text-[11px] font-semibold uppercase text-on-surface-variant whitespace-nowrap">
                  Event Type
                </th>
                <th className="py-3 px-3 text-[11px] font-semibold uppercase text-on-surface-variant whitespace-nowrap">
                  Invoice
                </th>
                <th className="py-3 px-3 text-[11px] font-semibold uppercase text-on-surface-variant whitespace-nowrap">
                  Actor
                </th>
                <th className="py-3 px-3 text-[11px] font-semibold uppercase text-on-surface-variant">
                  Summary Description
                </th>
                <th className="py-3 px-3 text-[11px] font-semibold uppercase text-on-surface-variant text-right whitespace-nowrap">
                  Details
                </th>
              </tr>
            </thead>
            <tbody className="divide-y divide-outline-variant text-[14px]">
              {loading && !data ? (
                <tr>
                  <td colSpan={6} className="py-8 px-4 text-center text-[13px] text-on-surface-variant">
                    Loading audit events...
                  </td>
                </tr>
              ) : !data || data.content.length === 0 ? (
                <tr>
                  <td colSpan={6} className="py-10 px-4 text-center text-[13px] text-on-surface-variant">
                    No audit events match your current filters.
                  </td>
                </tr>
              ) : (
                data.content.map((ev) => {
                  const isExpanded = expandedId === ev.id;
                  return (
                    <Fragment key={ev.id}>
                      <tr className="hover:bg-surface-container-low transition-colors">
                        <td className="py-3 px-3 whitespace-nowrap">
                          <div className="text-[12px] text-on-surface font-mono tabular-nums">
                            {new Date(ev.createdAt).toISOString().replace('T', ' ').slice(0, 19)} UTC
                          </div>
                          <div className="text-[11px] text-on-surface-variant tabular-nums">
                            {new Date(ev.createdAt).toLocaleTimeString()}
                          </div>
                        </td>
                        <td className="py-3 px-3 whitespace-nowrap">
                          <span
                            className={`inline-flex items-center px-2 py-0.5 rounded-full font-mono text-[11px] font-semibold border ${eventBadgeClasses(ev.eventType)}`}
                          >
                            {ev.eventType}
                          </span>
                        </td>
                        <td className="py-3 px-3">
                          <Link
                            to={`/invoices/${ev.invoiceId}`}
                            className="font-mono text-[12px] font-semibold text-primary-container hover:underline block"
                          >
                            {ev.invoiceNumber || ev.invoiceId.slice(0, 8)}
                          </Link>
                          <div className="text-[11px] text-on-surface-variant truncate max-w-[140px]">
                            {ev.vendorName || ev.originalFilename || '—'}
                          </div>
                        </td>
                        <td className="py-3 px-3">
                          <div className="flex items-center gap-1.5">
                            <span className="material-symbols-outlined !text-[16px] text-primary shrink-0">
                              {ev.actorType === 'CLERK' ? 'person' : 'memory'}
                            </span>
                            <span className="text-[12px] text-on-surface truncate max-w-[140px]">{ev.actorName}</span>
                          </div>
                        </td>
                        <td className="py-3 px-3 text-[13px] text-on-surface max-w-[320px] break-words">{ev.summary}</td>
                        <td className="py-3 px-3 text-right whitespace-nowrap">
                          {ev.details ? (
                            <button
                              type="button"
                              onClick={() => setExpandedId(isExpanded ? null : ev.id)}
                              className="inline-flex items-center gap-1 px-2.5 py-1 rounded-lg text-[12px] font-medium text-primary-container hover:bg-surface-container-low border border-outline-variant"
                            >
                              <span>{isExpanded ? 'Hide' : 'Inspect'}</span>
                              <span
                                className={`material-symbols-outlined !text-[16px] transition-transform ${
                                  isExpanded ? 'rotate-180' : ''
                                }`}
                              >
                                expand_more
                              </span>
                            </button>
                          ) : (
                            <span className="text-[12px] text-on-surface-variant">—</span>
                          )}
                        </td>
                      </tr>
                      {isExpanded && ev.details && (
                        <tr className="bg-surface-container-low/60">
                          <td colSpan={6} className="p-4 border-t border-outline-variant">
                            <pre className="bg-surface-container-lowest border border-outline-variant rounded-lg p-4 font-mono text-[12px] text-on-surface overflow-x-auto">
                              {JSON.stringify(ev.details, null, 2)}
                            </pre>
                          </td>
                        </tr>
                      )}
                    </Fragment>
                  );
                })
              )}
            </tbody>
          </table>
        </div>

        {data && data.totalElements > 0 && (
          <div className="px-6 py-4 border-t border-outline-variant flex items-center justify-between bg-surface-container-low/40">
            <span className="text-[13px] text-on-surface-variant tabular-nums">
              Showing {data.number * data.size + 1}–
              {Math.min((data.number + 1) * data.size, data.totalElements)} of {data.totalElements} events
            </span>
            <div className="flex items-center gap-2">
              <button
                type="button"
                disabled={data.number <= 0}
                onClick={() => setPage((p) => Math.max(0, p - 1))}
                className="px-3 py-1.5 rounded-lg border border-outline-variant bg-surface-container-lowest text-[13px] font-medium disabled:opacity-50"
              >
                Previous
              </button>
              <button
                type="button"
                disabled={data.number + 1 >= data.totalPages}
                onClick={() => setPage((p) => p + 1)}
                className="px-3 py-1.5 rounded-lg border border-outline-variant bg-surface-container-lowest text-[13px] font-medium disabled:opacity-50"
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
