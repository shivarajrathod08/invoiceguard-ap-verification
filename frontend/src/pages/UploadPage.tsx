import { useEffect, useRef, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { api } from '../api/client';
import { StatusBadge, formatBytes } from '../components/StatusBadge';
import type { InvoiceSummary, SystemInfoResponse } from '../types/invoice';

interface UploadPageProps {
  clerkName: string;
}

const ALLOWED_EXTS = ['pdf', 'png', 'jpg', 'jpeg'];

export function UploadPage({ clerkName }: UploadPageProps) {
  const navigate = useNavigate();
  const fileInputRef = useRef<HTMLInputElement | null>(null);

  const [selectedFile, setSelectedFile] = useState<File | null>(null);
  const [uploaderName, setUploaderName] = useState(clerkName);
  const [notes, setNotes] = useState('');
  const [dragActive, setDragActive] = useState(false);
  const [uploading, setUploading] = useState(false);
  const [progressPct, setProgressPct] = useState(0);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [recentUploads, setRecentUploads] = useState<InvoiceSummary[]>([]);
  const [systemInfo, setSystemInfo] = useState<SystemInfoResponse | null>(null);

  useEffect(() => {
    setUploaderName(clerkName);
  }, [clerkName]);

  useEffect(() => {
    void api.listInvoices({ page: 0, size: 5, sortBy: 'createdAt', sortDir: 'desc' })
      .then((res) => setRecentUploads(res.content))
      .catch(() => {});
    void api.getSystemInfo()
      .then(setSystemInfo)
      .catch(() => {});
  }, []);

  const maxMb = systemInfo?.maxUploadMb ?? 15;

  const validateClientFile = (file: File): string | null => {
    const ext = file.name.split('.').pop()?.toLowerCase() ?? '';
    if (!ALLOWED_EXTS.includes(ext)) {
      return `Unsupported file format (.${ext || 'unknown'}). Please upload a PDF, PNG, JPG, or JPEG file.`;
    }
    if (file.size === 0) {
      return 'The selected file is empty (0 bytes).';
    }
    if (file.size > maxMb * 1024 * 1024) {
      return `File exceeds the ${maxMb} MB size limit (${formatBytes(file.size)}).`;
    }
    return null;
  };

  const handleFileSelected = (file: File | undefined) => {
    if (!file) return;
    const err = validateClientFile(file);
    if (err) {
      setErrorMsg(err);
      setSelectedFile(null);
      return;
    }
    setErrorMsg(null);
    setSelectedFile(file);
    setProgressPct(0);
  };

  const handleSubmit = async () => {
    if (!selectedFile || uploading) return;
    setUploading(true);
    setErrorMsg(null);
    setProgressPct(5);
    try {
      const created = await api.uploadInvoice(selectedFile, uploaderName, notes, (pct) => {
        setProgressPct(pct);
      });
      navigate(`/processing/${created.id}`);
    } catch (e) {
      setErrorMsg(e instanceof Error ? e.message : 'Upload failed. Please verify the file and try again.');
      setUploading(false);
    }
  };

  return (
    <div className="max-w-5xl mx-auto space-y-6">
      <section className="space-y-1">
        <h2 className="text-[28px] font-semibold tracking-tight text-on-surface">
          Upload Supplier Invoice
        </h2>
        <p className="text-[14px] text-on-surface-variant max-w-3xl">
          Submit vendor invoices for automated Gemini multimodal extraction, deterministic BigDecimal
          financial validation, and real-time 3-layer duplicate invoice detection.
        </p>
      </section>

      {systemInfo && !systemInfo.geminiConfigured && (
        <div
          role="alert"
          className="bg-tertiary-fixed border border-tertiary-fixed-dim text-on-tertiary-fixed-variant rounded-xl p-4 flex items-start gap-3"
        >
          <span className="material-symbols-outlined shrink-0 mt-0.5">warning</span>
          <div className="text-[13px]">
            <span className="font-semibold">Gemini API key is not configured on the backend:</span>{' '}
            Uploaded documents will still be hashed for duplicate checks, but AI extraction will transition to{' '}
            <code className="font-mono font-semibold">FAILED</code> and allow manual entry. Configure{' '}
            <code className="font-mono">GEMINI_API_KEY</code> on the server to enable automated extraction.
          </div>
        </div>
      )}

      <section className="bg-surface-container-lowest border border-outline-variant rounded-xl p-6 space-y-6">
        {errorMsg && (
          <div
            role="alert"
            className="bg-error-container border border-error/40 text-on-error-container rounded-lg p-4 flex items-start justify-between gap-4"
          >
            <div className="flex items-start gap-3">
              <span className="material-symbols-outlined text-error shrink-0 mt-0.5">error</span>
              <div className="text-[13px]">
                <span className="font-semibold">Upload failed:</span> {errorMsg}
              </div>
            </div>
            <button
              type="button"
              aria-label="Dismiss error"
              onClick={() => setErrorMsg(null)}
              className="text-on-error-container hover:text-error p-1 rounded-lg"
            >
              <span className="material-symbols-outlined !text-[18px]">close</span>
            </button>
          </div>
        )}

        {/* Drag-and-Drop Zone */}
        <div
          onDragOver={(e) => {
            e.preventDefault();
            setDragActive(true);
          }}
          onDragLeave={() => setDragActive(false)}
          onDrop={(e) => {
            e.preventDefault();
            setDragActive(false);
            handleFileSelected(e.dataTransfer.files?.[0]);
          }}
          onClick={() => fileInputRef.current?.click()}
          className={`border-2 border-dashed rounded-xl p-10 text-center flex flex-col items-center justify-center gap-4 cursor-pointer transition-colors ${
            dragActive
              ? 'border-primary-container bg-surface-container-low'
              : 'border-outline-variant bg-surface-container-low/50 hover:bg-surface-container-low'
          }`}
        >
          <div className="w-12 h-12 rounded-full bg-surface-container-lowest border border-outline-variant flex items-center justify-center text-primary-container">
            <span className="material-symbols-outlined !text-[26px]">cloud_upload</span>
          </div>
          <div className="space-y-1">
            <h3 className="text-[16px] font-semibold text-on-surface">
              Drag and drop supplier invoice here
            </h3>
            <p className="text-[13px] text-on-surface-variant">
              Supported formats: <span className="font-medium text-on-surface">PDF, PNG, JPG, JPEG</span> •
              Maximum file size: <span className="font-medium text-on-surface">{maxMb} MB</span>
            </p>
          </div>
          <input
            ref={fileInputRef}
            type="file"
            accept=".pdf,.png,.jpg,.jpeg,application/pdf,image/png,image/jpeg"
            className="hidden"
            onChange={(e) => handleFileSelected(e.target.files?.[0])}
          />
          <button
            type="button"
            onClick={(e) => {
              e.stopPropagation();
              fileInputRef.current?.click();
            }}
            className="inline-flex items-center gap-2 px-4 py-2 rounded-lg bg-primary-container text-on-primary text-[14px] font-medium hover:bg-primary transition-colors"
          >
            <span className="material-symbols-outlined !text-[18px]">folder_open</span>
            <span>Browse Files</span>
          </button>
        </div>

        {/* Selected File & Progress Card */}
        {selectedFile && (
          <div className="border border-outline-variant rounded-xl bg-surface-container-low/40 p-4 space-y-4">
            <div className="flex items-center justify-between gap-4">
              <div className="flex items-center gap-3 min-w-0">
                <div className="w-10 h-10 rounded-lg bg-primary-fixed text-on-primary-fixed flex items-center justify-center shrink-0">
                  <span className="material-symbols-outlined !text-[22px]">
                    {selectedFile.type === 'application/pdf' || selectedFile.name.toLowerCase().endsWith('.pdf')
                      ? 'picture_as_pdf'
                      : 'image'}
                  </span>
                </div>
                <div className="min-w-0">
                  <div className="text-[14px] font-medium text-on-surface truncate">
                    {selectedFile.name} • {formatBytes(selectedFile.size)}
                  </div>
                  <div className="text-[12px] text-on-surface-variant">
                    {uploading
                      ? `${progressPct}% uploaded • Submitting to pipeline...`
                      : 'Ready for SHA-256 check & Gemini AI extraction'}
                  </div>
                </div>
              </div>
              {!uploading && (
                <button
                  type="button"
                  aria-label="Remove file"
                  onClick={() => {
                    setSelectedFile(null);
                    setProgressPct(0);
                  }}
                  className="text-on-surface-variant hover:text-error p-1.5 rounded-lg hover:bg-surface-container-lowest"
                >
                  <span className="material-symbols-outlined">close</span>
                </button>
              )}
            </div>

            <div className="w-full bg-surface-container-highest rounded-full h-2 overflow-hidden">
              <div
                className="bg-primary-container h-2 rounded-full transition-all duration-200"
                style={{ width: `${uploading ? progressPct : 100}%` }}
              />
            </div>

            <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 pt-1">
              <span className="text-[13px] text-on-surface-variant">
                Automated OCR, BigDecimal math audit &amp; duplicate check begin immediately upon submission.
              </span>
              <button
                type="button"
                disabled={uploading}
                onClick={() => void handleSubmit()}
                className="inline-flex items-center justify-center gap-2 px-5 py-2.5 rounded-lg bg-primary-container text-on-primary text-[14px] font-medium hover:bg-primary disabled:opacity-60 transition-colors shrink-0"
              >
                <span className="material-symbols-outlined !text-[18px]">verified</span>
                <span>{uploading ? 'Uploading...' : 'Submit for Verification'}</span>
              </button>
            </div>
          </div>
        )}

        {/* Metadata Fields */}
        <div className="grid grid-cols-1 md:grid-cols-2 gap-6 pt-2 border-t border-outline-variant">
          <div className="space-y-1.5">
            <label htmlFor="clerk-name" className="block text-[14px] font-medium text-on-surface">
              Uploaded By / Clerk Name
            </label>
            <input
              id="clerk-name"
              type="text"
              value={uploaderName}
              onChange={(e) => setUploaderName(e.target.value)}
              placeholder="e.g., M. Vance"
              className="w-full h-10 px-3 rounded-lg bg-surface-container-lowest border border-outline-variant text-[14px] text-on-surface focus:outline-none focus:ring-2 focus:ring-primary-container"
            />
          </div>
          <div className="space-y-1.5">
            <label htmlFor="clerk-notes" className="block text-[14px] font-medium text-on-surface">
              Notes <span className="text-on-surface-variant font-normal">(Optional)</span>
            </label>
            <textarea
              id="clerk-notes"
              rows={2}
              value={notes}
              onChange={(e) => setNotes(e.target.value)}
              placeholder="Add department code, PO reference, or batch context..."
              className="w-full px-3 py-2 rounded-lg bg-surface-container-lowest border border-outline-variant text-[14px] text-on-surface focus:outline-none focus:ring-2 focus:ring-primary-container resize-none"
            />
          </div>
        </div>
      </section>

      {/* Recent Uploads Table */}
      <section className="bg-surface-container-lowest border border-outline-variant rounded-xl overflow-hidden">
        <div className="px-6 py-4 border-b border-outline-variant flex items-center justify-between">
          <div>
            <h3 className="text-[16px] font-semibold text-on-surface">Recent Uploads &amp; Processing Queue</h3>
            <p className="text-[13px] text-on-surface-variant">
              Latest submitted municipal supplier invoices
            </p>
          </div>
          <Link to="/invoices" className="text-[12px] font-medium text-primary hover:underline">
            View All
          </Link>
        </div>

        <div className="overflow-x-auto">
          <table className="w-full text-left border-collapse">
            <thead>
              <tr className="bg-surface-container-low/70 border-b border-outline-variant text-[11px] font-semibold uppercase tracking-wider text-on-surface-variant">
                <th className="py-3 px-6">File Name</th>
                <th className="py-3 px-6">Submitted</th>
                <th className="py-3 px-6">Clerk</th>
                <th className="py-3 px-6 text-right">Status</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-outline-variant text-[14px]">
              {recentUploads.length === 0 ? (
                <tr>
                  <td colSpan={4} className="py-6 px-6 text-center text-[13px] text-on-surface-variant">
                    No uploads recorded yet.
                  </td>
                </tr>
              ) : (
                recentUploads.map((item) => (
                  <tr key={item.id} className="hover:bg-surface-container-low/40">
                    <td className="py-3.5 px-6 font-medium text-on-surface">
                      <Link
                        to={item.status === 'PROCESSING' || item.status === 'UPLOADED' ? `/processing/${item.id}` : `/invoices/${item.id}`}
                        className="inline-flex items-center gap-2 hover:text-primary"
                      >
                        <span className="material-symbols-outlined !text-[18px] text-primary-container">
                          {item.contentType === 'application/pdf' ? 'description' : 'image'}
                        </span>
                        <span>{item.originalFilename}</span>
                      </Link>
                    </td>
                    <td className="py-3.5 px-6 text-on-surface-variant tabular-nums">
                      {new Date(item.createdAt).toLocaleString()}
                    </td>
                    <td className="py-3.5 px-6 text-on-surface">{item.uploadedBy || 'AP Clerk'}</td>
                    <td className="py-3.5 px-6 text-right">
                      <StatusBadge status={item.status} />
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </section>
    </div>
  );
}
