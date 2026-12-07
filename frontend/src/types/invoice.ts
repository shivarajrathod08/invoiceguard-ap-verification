export type InvoiceStatus =
  | 'UPLOADED'
  | 'PROCESSING'
  | 'READY_FOR_REVIEW'
  | 'NEEDS_REVIEW'
  | 'FAILED'
  | 'VERIFIED'
  | 'REJECTED';

export type DuplicateStatus = 'NONE' | 'EXACT_FILE' | 'EXACT_IDENTITY' | 'POTENTIAL';

export type ValidationRuleStatus = 'PASS' | 'WARNING' | 'FAIL';

export type AuditEventType =
  | 'INVOICE_UPLOADED'
  | 'EXTRACTION_STARTED'
  | 'EXTRACTION_COMPLETED'
  | 'EXTRACTION_FAILED'
  | 'VALIDATION_COMPLETED'
  | 'DUPLICATE_DETECTED'
  | 'FIELD_CORRECTED'
  | 'INVOICE_VERIFIED'
  | 'INVOICE_REJECTED';

export interface LineItem {
  id?: string;
  lineIndex?: number;
  description: string | null;
  quantity: number | string | null;
  unitPrice: number | string | null;
  taxRate: number | string | null;
  taxAmount: number | string | null;
  lineTotal: number | string | null;
}

export interface ValidationRuleResult {
  ruleId: string;
  status: ValidationRuleStatus;
  explanation: string;
  expectedValue: string;
  extractedValue: string;
  recommendedAction: string;
}

export interface DuplicateCheckResult {
  duplicateStatus: DuplicateStatus;
  matchedInvoiceId: string | null;
  matchedInvoiceNumber: string | null;
  matchedVendorName: string | null;
  matchedInvoiceStatus: string | null;
  matchedCreatedAt: string | null;
  matchingFields: string[];
  reason: string | null;
  recommendedAction: string | null;
}

export interface InvoiceSummary {
  id: string;
  originalFilename: string;
  contentType: string;
  fileSizeBytes: number;
  status: InvoiceStatus;
  vendorName: string | null;
  invoiceNumber: string | null;
  invoiceDate: string | null;
  dueDate: string | null;
  currency: string | null;
  grandTotal: number | null;
  duplicateStatus: DuplicateStatus;
  duplicateMatchInvoiceId: string | null;
  validationPassedCount: number;
  validationWarningCount: number;
  validationFailCount: number;
  uploadedBy: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface InvoiceDetail {
  id: string;
  originalFilename: string;
  contentType: string;
  fileSizeBytes: number;
  fileSha256: string;
  storageMode: string;
  previewAvailable: boolean;
  status: InvoiceStatus;
  uploadedBy: string | null;
  uploadNotes: string | null;
  vendorName: string | null;
  vendorAddress: string | null;
  vendorTaxId: string | null;
  invoiceNumber: string | null;
  invoiceDate: string | null;
  dueDate: string | null;
  currency: string | null;
  purchaseOrderNumber: string | null;
  subtotal: number | null;
  taxRate: number | null;
  taxAmount: number | null;
  discountAmount: number | null;
  grandTotal: number | null;
  lineItems: LineItem[];
  aiModel: string | null;
  extractionNotes: string | null;
  evidenceSnippets: string[];
  rawExtraction: unknown;
  extractionError: string | null;
  validationResults: ValidationRuleResult[];
  validationPassedCount: number;
  validationWarningCount: number;
  validationFailCount: number;
  duplicateStatus: DuplicateStatus;
  duplicateMatchInvoiceId: string | null;
  duplicateDetails: DuplicateCheckResult | null;
  reviewedBy: string | null;
  reviewComment: string | null;
  reviewedAt: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface PagedInvoicesResponse {
  content: InvoiceSummary[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface AuditEvent {
  id: string;
  invoiceId: string;
  invoiceNumber: string | null;
  vendorName: string | null;
  originalFilename: string | null;
  eventType: AuditEventType;
  actorType: 'SYSTEM' | 'CLERK';
  actorName: string;
  summary: string;
  details: Record<string, unknown> | null;
  createdAt: string;
}

export interface PagedAuditResponse {
  content: AuditEvent[];
  number: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface DashboardSummary {
  totalInvoicesReceived: number;
  awaitingReview: number;
  flaggedDuplicates: number;
  validationIssues: number;
  verifiedInvoices: number;
  statusDistribution: Record<InvoiceStatus, number>;
  recentActivity: InvoiceSummary[];
  priorityQueue: InvoiceSummary[];
}

export interface HealthResponse {
  status: string;
  database: string;
  flywayVersion: string;
  geminiConfigured: boolean;
  environment: string;
  timestamp: string;
}

export interface SystemInfoResponse {
  applicationName: string;
  version: string;
  environment: string;
  geminiConfigured: boolean;
  geminiModel: string;
  structuredJsonSchemaEnabled: boolean;
  untrustedInputIsolationEnabled: boolean;
  databaseStatus: string;
  flywayMigrationVersion: string;
  storageMode: string;
  storageNotice: string;
  supportedFormats: string[];
  maxUploadMb: number;
  monetaryPrecisionPolicy: string;
  duplicateDetectionPolicy: string;
  guardrailNotice: string;
}

export interface InvoiceUpdatePayload {
  vendorName: string | null;
  vendorAddress: string | null;
  vendorTaxId: string | null;
  invoiceNumber: string | null;
  invoiceDate: string | null;
  dueDate: string | null;
  currency: string | null;
  purchaseOrderNumber: string | null;
  subtotal: number | null;
  taxRate: number | null;
  taxAmount: number | null;
  discountAmount: number | null;
  grandTotal: number | null;
  lineItems: {
    description: string | null;
    quantity: number | null;
    unitPrice: number | null;
    taxRate: number | null;
    taxAmount: number | null;
    lineTotal: number | null;
  }[];
  editedBy: string;
  editNote?: string;
}
