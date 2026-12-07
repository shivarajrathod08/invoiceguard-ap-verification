package com.invoiceguard.invoice;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "invoices")
public class InvoiceEntity {

    @Id
    private UUID id;

    @Column(name = "original_filename", nullable = false, length = 255)
    private String originalFilename;

    @Column(name = "content_type", nullable = false, length = 100)
    private String contentType;

    @Column(name = "file_size_bytes", nullable = false)
    private long fileSizeBytes;

    @Column(name = "file_sha256", nullable = false, length = 64)
    private String fileSha256;

    @Column(name = "storage_mode", nullable = false, length = 40)
    private String storageMode = "TEMPORARY_IN_MEMORY";

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private InvoiceStatus status = InvoiceStatus.UPLOADED;

    @Column(name = "uploaded_by", length = 120)
    private String uploadedBy;

    @Column(name = "upload_notes", columnDefinition = "TEXT")
    private String uploadNotes;

    @Column(name = "vendor_name", length = 255)
    private String vendorName;

    @Column(name = "normalized_vendor_name", length = 255)
    private String normalizedVendorName;

    @Column(name = "vendor_address", columnDefinition = "TEXT")
    private String vendorAddress;

    @Column(name = "vendor_tax_id", length = 100)
    private String vendorTaxId;

    @Column(name = "invoice_number", length = 120)
    private String invoiceNumber;

    @Column(name = "normalized_invoice_number", length = 120)
    private String normalizedInvoiceNumber;

    @Column(name = "invoice_date")
    private LocalDate invoiceDate;

    @Column(name = "due_date")
    private LocalDate dueDate;

    @Column(name = "currency", length = 16)
    private String currency;

    @Column(name = "purchase_order_number", length = 120)
    private String purchaseOrderNumber;

    @Column(name = "subtotal", precision = 19, scale = 4)
    private BigDecimal subtotal;

    @Column(name = "tax_rate", precision = 9, scale = 4)
    private BigDecimal taxRate;

    @Column(name = "tax_amount", precision = 19, scale = 4)
    private BigDecimal taxAmount;

    @Column(name = "discount_amount", precision = 19, scale = 4)
    private BigDecimal discountAmount;

    @Column(name = "grand_total", precision = 19, scale = 4)
    private BigDecimal grandTotal;

    @Column(name = "ai_model", length = 80)
    private String aiModel;

    @Column(name = "extraction_notes", columnDefinition = "TEXT")
    private String extractionNotes;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "evidence_snippets_json", columnDefinition = "jsonb")
    private String evidenceSnippetsJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "raw_extraction_json", columnDefinition = "jsonb")
    private String rawExtractionJson;

    @Column(name = "extraction_error", columnDefinition = "TEXT")
    private String extractionError;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "validation_results_json", columnDefinition = "jsonb")
    private String validationResultsJson;

    @Column(name = "validation_passed_count", nullable = false)
    private int validationPassedCount;

    @Column(name = "validation_warning_count", nullable = false)
    private int validationWarningCount;

    @Column(name = "validation_fail_count", nullable = false)
    private int validationFailCount;

    @Enumerated(EnumType.STRING)
    @Column(name = "duplicate_status", nullable = false, length = 32)
    private DuplicateStatus duplicateStatus = DuplicateStatus.NONE;

    @Column(name = "duplicate_match_invoice_id")
    private UUID duplicateMatchInvoiceId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "duplicate_details_json", columnDefinition = "jsonb")
    private String duplicateDetailsJson;

    @Column(name = "reviewed_by", length = 120)
    private String reviewedBy;

    @Column(name = "review_comment", columnDefinition = "TEXT")
    private String reviewComment;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @OneToMany(mappedBy = "invoice", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("lineIndex ASC")
    private List<InvoiceLineItemEntity> lineItems = new ArrayList<>();

    @PrePersist
    public void prePersist() {
        Instant now = Instant.now();
        if (id == null) {
            id = UUID.randomUUID();
        }
        if (createdAt == null) {
            createdAt = now;
        }
        updatedAt = now;
    }

    @PreUpdate
    public void preUpdate() {
        updatedAt = Instant.now();
    }

    public void replaceLineItems(List<InvoiceLineItemEntity> items) {
        this.lineItems.clear();
        if (items != null) {
            int idx = 0;
            for (InvoiceLineItemEntity item : items) {
                item.setInvoice(this);
                item.setLineIndex(idx++);
                this.lineItems.add(item);
            }
        }
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public String getOriginalFilename() { return originalFilename; }
    public void setOriginalFilename(String originalFilename) { this.originalFilename = originalFilename; }

    public String getContentType() { return contentType; }
    public void setContentType(String contentType) { this.contentType = contentType; }

    public long getFileSizeBytes() { return fileSizeBytes; }
    public void setFileSizeBytes(long fileSizeBytes) { this.fileSizeBytes = fileSizeBytes; }

    public String getFileSha256() { return fileSha256; }
    public void setFileSha256(String fileSha256) { this.fileSha256 = fileSha256; }

    public String getStorageMode() { return storageMode; }
    public void setStorageMode(String storageMode) { this.storageMode = storageMode; }

    public InvoiceStatus getStatus() { return status; }
    public void setStatus(InvoiceStatus status) { this.status = status; }

    public String getUploadedBy() { return uploadedBy; }
    public void setUploadedBy(String uploadedBy) { this.uploadedBy = uploadedBy; }

    public String getUploadNotes() { return uploadNotes; }
    public void setUploadNotes(String uploadNotes) { this.uploadNotes = uploadNotes; }

    public String getVendorName() { return vendorName; }
    public void setVendorName(String vendorName) { this.vendorName = vendorName; }

    public String getNormalizedVendorName() { return normalizedVendorName; }
    public void setNormalizedVendorName(String normalizedVendorName) { this.normalizedVendorName = normalizedVendorName; }

    public String getVendorAddress() { return vendorAddress; }
    public void setVendorAddress(String vendorAddress) { this.vendorAddress = vendorAddress; }

    public String getVendorTaxId() { return vendorTaxId; }
    public void setVendorTaxId(String vendorTaxId) { this.vendorTaxId = vendorTaxId; }

    public String getInvoiceNumber() { return invoiceNumber; }
    public void setInvoiceNumber(String invoiceNumber) { this.invoiceNumber = invoiceNumber; }

    public String getNormalizedInvoiceNumber() { return normalizedInvoiceNumber; }
    public void setNormalizedInvoiceNumber(String normalizedInvoiceNumber) { this.normalizedInvoiceNumber = normalizedInvoiceNumber; }

    public LocalDate getInvoiceDate() { return invoiceDate; }
    public void setInvoiceDate(LocalDate invoiceDate) { this.invoiceDate = invoiceDate; }

    public LocalDate getDueDate() { return dueDate; }
    public void setDueDate(LocalDate dueDate) { this.dueDate = dueDate; }

    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }

    public String getPurchaseOrderNumber() { return purchaseOrderNumber; }
    public void setPurchaseOrderNumber(String purchaseOrderNumber) { this.purchaseOrderNumber = purchaseOrderNumber; }

    public BigDecimal getSubtotal() { return subtotal; }
    public void setSubtotal(BigDecimal subtotal) { this.subtotal = subtotal; }

    public BigDecimal getTaxRate() { return taxRate; }
    public void setTaxRate(BigDecimal taxRate) { this.taxRate = taxRate; }

    public BigDecimal getTaxAmount() { return taxAmount; }
    public void setTaxAmount(BigDecimal taxAmount) { this.taxAmount = taxAmount; }

    public BigDecimal getDiscountAmount() { return discountAmount; }
    public void setDiscountAmount(BigDecimal discountAmount) { this.discountAmount = discountAmount; }

    public BigDecimal getGrandTotal() { return grandTotal; }
    public void setGrandTotal(BigDecimal grandTotal) { this.grandTotal = grandTotal; }

    public String getAiModel() { return aiModel; }
    public void setAiModel(String aiModel) { this.aiModel = aiModel; }

    public String getExtractionNotes() { return extractionNotes; }
    public void setExtractionNotes(String extractionNotes) { this.extractionNotes = extractionNotes; }

    public String getEvidenceSnippetsJson() { return evidenceSnippetsJson; }
    public void setEvidenceSnippetsJson(String evidenceSnippetsJson) { this.evidenceSnippetsJson = evidenceSnippetsJson; }

    public String getRawExtractionJson() { return rawExtractionJson; }
    public void setRawExtractionJson(String rawExtractionJson) { this.rawExtractionJson = rawExtractionJson; }

    public String getExtractionError() { return extractionError; }
    public void setExtractionError(String extractionError) { this.extractionError = extractionError; }

    public String getValidationResultsJson() { return validationResultsJson; }
    public void setValidationResultsJson(String validationResultsJson) { this.validationResultsJson = validationResultsJson; }

    public int getValidationPassedCount() { return validationPassedCount; }
    public void setValidationPassedCount(int validationPassedCount) { this.validationPassedCount = validationPassedCount; }

    public int getValidationWarningCount() { return validationWarningCount; }
    public void setValidationWarningCount(int validationWarningCount) { this.validationWarningCount = validationWarningCount; }

    public int getValidationFailCount() { return validationFailCount; }
    public void setValidationFailCount(int validationFailCount) { this.validationFailCount = validationFailCount; }

    public DuplicateStatus getDuplicateStatus() { return duplicateStatus; }
    public void setDuplicateStatus(DuplicateStatus duplicateStatus) { this.duplicateStatus = duplicateStatus; }

    public UUID getDuplicateMatchInvoiceId() { return duplicateMatchInvoiceId; }
    public void setDuplicateMatchInvoiceId(UUID duplicateMatchInvoiceId) { this.duplicateMatchInvoiceId = duplicateMatchInvoiceId; }

    public String getDuplicateDetailsJson() { return duplicateDetailsJson; }
    public void setDuplicateDetailsJson(String duplicateDetailsJson) { this.duplicateDetailsJson = duplicateDetailsJson; }

    public String getReviewedBy() { return reviewedBy; }
    public void setReviewedBy(String reviewedBy) { this.reviewedBy = reviewedBy; }

    public String getReviewComment() { return reviewComment; }
    public void setReviewComment(String reviewComment) { this.reviewComment = reviewComment; }

    public Instant getReviewedAt() { return reviewedAt; }
    public void setReviewedAt(Instant reviewedAt) { this.reviewedAt = reviewedAt; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }

    public List<InvoiceLineItemEntity> getLineItems() { return lineItems; }
    public void setLineItems(List<InvoiceLineItemEntity> lineItems) { this.lineItems = lineItems; }
}
