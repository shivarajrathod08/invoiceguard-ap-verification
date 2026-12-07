import type {
  AuditEvent,
  AuditEventType,
  DashboardSummary,
  HealthResponse,
  InvoiceDetail,
  InvoiceStatus,
  InvoiceUpdatePayload,
  PagedAuditResponse,
  PagedInvoicesResponse,
  SystemInfoResponse,
} from '../types/invoice';

async function requestJson<T>(url: string, init?: RequestInit): Promise<T> {
  const res = await fetch(url, init);
  if (!res.ok) {
    let message = `Request failed (${res.status})`;
    try {
      const errBody = await res.json();
      if (errBody?.message) {
        message = errBody.message;
      }
    } catch {
      // ignore non-JSON error body
    }
    throw new Error(message);
  }
  return res.json() as Promise<T>;
}

export const api = {
  getDashboardSummary(): Promise<DashboardSummary> {
    return requestJson<DashboardSummary>('/api/dashboard/summary');
  },

  listInvoices(params: {
    search?: string;
    status?: InvoiceStatus | '';
    fromDate?: string;
    toDate?: string;
    sortBy?: string;
    sortDir?: 'asc' | 'desc';
    page?: number;
    size?: number;
  }): Promise<PagedInvoicesResponse> {
    const sp = new URLSearchParams();
    if (params.search) sp.set('search', params.search);
    if (params.status) sp.set('status', params.status);
    if (params.fromDate) sp.set('fromDate', params.fromDate);
    if (params.toDate) sp.set('toDate', params.toDate);
    if (params.sortBy) sp.set('sortBy', params.sortBy);
    if (params.sortDir) sp.set('sortDir', params.sortDir);
    sp.set('page', String(params.page ?? 0));
    sp.set('size', String(params.size ?? 10));
    return requestJson<PagedInvoicesResponse>(`/api/invoices?${sp.toString()}`);
  },

  getInvoice(id: string): Promise<InvoiceDetail> {
    return requestJson<InvoiceDetail>(`/api/invoices/${id}`);
  },

  uploadInvoice(
    file: File,
    uploadedBy: string,
    notes: string,
    onProgress?: (pct: number) => void
  ): Promise<InvoiceDetail> {
    return new Promise((resolve, reject) => {
      const formData = new FormData();
      formData.append('file', file);

      const sp = new URLSearchParams();
      if (uploadedBy.trim()) sp.set('uploadedBy', uploadedBy.trim());
      if (notes.trim()) sp.set('notes', notes.trim());

      const xhr = new XMLHttpRequest();
      xhr.open('POST', `/api/invoices/upload?${sp.toString()}`);

      xhr.upload.onprogress = (ev) => {
        if (ev.lengthComputable && onProgress) {
          onProgress(Math.round((ev.loaded / ev.total) * 100));
        }
      };

      xhr.onload = () => {
        if (xhr.status >= 200 && xhr.status < 300) {
          try {
            resolve(JSON.parse(xhr.responseText) as InvoiceDetail);
          } catch {
            reject(new Error('Invalid server response after upload.'));
          }
        } else {
          let msg = `Upload failed (${xhr.status})`;
          try {
            const parsed = JSON.parse(xhr.responseText);
            if (parsed?.message) msg = parsed.message;
          } catch {
            // ignore
          }
          reject(new Error(msg));
        }
      };

      xhr.onerror = () => reject(new Error('Network error occurred while uploading invoice.'));
      xhr.send(formData);
    });
  },

  retryExtraction(id: string): Promise<InvoiceDetail> {
    return requestJson<InvoiceDetail>(`/api/invoices/${id}/retry-extraction`, {
      method: 'POST',
    });
  },

  updateInvoice(id: string, payload: InvoiceUpdatePayload): Promise<InvoiceDetail> {
    return requestJson<InvoiceDetail>(`/api/invoices/${id}`, {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    });
  },

  reviewInvoice(
    id: string,
    payload: { decision: 'VERIFY' | 'REJECT'; reviewerName: string; comment: string }
  ): Promise<InvoiceDetail> {
    return requestJson<InvoiceDetail>(`/api/invoices/${id}/review`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    });
  },

  getInvoiceAudit(id: string): Promise<AuditEvent[]> {
    return requestJson<AuditEvent[]>(`/api/invoices/${id}/audit`);
  },

  searchAuditLog(params: {
    eventType?: AuditEventType | '';
    actorType?: 'SYSTEM' | 'CLERK' | '';
    search?: string;
    page?: number;
    size?: number;
  }): Promise<PagedAuditResponse> {
    const sp = new URLSearchParams();
    if (params.eventType) sp.set('eventType', params.eventType);
    if (params.actorType) sp.set('actorType', params.actorType);
    if (params.search) sp.set('search', params.search);
    sp.set('page', String(params.page ?? 0));
    sp.set('size', String(params.size ?? 25));
    return requestJson<PagedAuditResponse>(`/api/audit?${sp.toString()}`);
  },

  getHealth(): Promise<HealthResponse> {
    return requestJson<HealthResponse>('/api/health');
  },

  getSystemInfo(): Promise<SystemInfoResponse> {
    return requestJson<SystemInfoResponse>('/api/system/info');
  },
};
