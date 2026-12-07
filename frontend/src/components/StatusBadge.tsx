import type { DuplicateStatus, InvoiceStatus } from '../types/invoice';

const STATUS_STYLES: Record<InvoiceStatus, { label: string; classes: string }> = {
  UPLOADED: {
    label: 'Uploaded',
    classes: 'bg-surface-container text-on-surface border-outline-variant',
  },
  PROCESSING: {
    label: 'Processing',
    classes: 'bg-secondary-container text-on-secondary-container border-secondary-fixed-dim',
  },
  READY_FOR_REVIEW: {
    label: 'Ready for Review',
    classes: 'bg-primary-fixed text-on-primary-fixed-variant border-primary-fixed-dim',
  },
  NEEDS_REVIEW: {
    label: 'Needs Review',
    classes: 'bg-tertiary-fixed text-on-tertiary-fixed-variant border-tertiary-fixed-dim',
  },
  FAILED: {
    label: 'Failed',
    classes: 'bg-error-container text-on-error-container border-error/40',
  },
  VERIFIED: {
    label: 'Verified',
    classes: 'bg-[#ECFDF5] text-[#065F46] border-[#A7F3D0]',
  },
  REJECTED: {
    label: 'Rejected',
    classes: 'bg-error-container text-on-error-container border-error',
  },
};

export function StatusBadge({ status }: { status: InvoiceStatus }) {
  const cfg = STATUS_STYLES[status] ?? STATUS_STYLES.UPLOADED;
  return (
    <span
      className={`inline-flex items-center px-2.5 py-0.5 rounded-full border text-[11px] font-semibold tracking-wide whitespace-nowrap ${cfg.classes}`}
    >
      {cfg.label}
    </span>
  );
}

export function DuplicateBadge({ status }: { status: DuplicateStatus }) {
  if (status === 'NONE') return null;
  if (status === 'EXACT_FILE') {
    return (
      <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded-full text-[11px] font-semibold bg-error-container text-on-error-container border border-error whitespace-nowrap">
        <span className="material-symbols-outlined !text-[14px]">content_copy</span>
        Exact File Duplicate
      </span>
    );
  }
  if (status === 'EXACT_IDENTITY') {
    return (
      <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded-full text-[11px] font-semibold bg-error-container text-on-error-container border border-error whitespace-nowrap">
        <span className="material-symbols-outlined !text-[14px]">content_copy</span>
        Duplicate Invoice #
      </span>
    );
  }
  return (
    <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded-full text-[11px] font-semibold bg-tertiary-fixed text-on-tertiary-fixed-variant border border-tertiary-fixed-dim whitespace-nowrap">
      <span className="material-symbols-outlined !text-[14px]">warning</span>
      Potential Duplicate
    </span>
  );
}

export function formatMoney(amount: number | null | undefined, currency?: string | null): string {
  if (amount === null || amount === undefined || Number.isNaN(amount)) return '—';
  const cur = currency && /^[A-Z]{3}$/.test(currency.toUpperCase()) ? currency.toUpperCase() : 'USD';
  try {
    return new Intl.NumberFormat('en-US', {
      style: 'currency',
      currency: cur,
      minimumFractionDigits: 2,
      maximumFractionDigits: 2,
    }).format(amount);
  } catch {
    return `${cur} ${amount.toFixed(2)}`;
  }
}

export function formatBytes(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
}
