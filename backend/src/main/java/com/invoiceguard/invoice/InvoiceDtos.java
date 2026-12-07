package com.invoiceguard.invoice;

import com.fasterxml.jackson.databind.JsonNode;
import com.invoiceguard.duplicate.DuplicateCheckResult;
import com.invoiceguard.validation.ValidationRuleResult;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class InvoiceDtos {

    private InvoiceDtos() {}

    public record LineItemDto(
            UUID id,
            int lineIndex,
            String description,
            BigDecimal quantity,
            BigDecimal unitPrice,
            BigDecimal taxRate,
            BigDecimal taxAmount,
            BigDecimal lineTotal
    ) {}

    public record InvoiceSummaryDto(
            UUID id,
            String originalFilename,
            String contentType,
            long fileSizeBytes,
            InvoiceStatus status,
            String vendorName,
            String invoiceNumber,
            LocalDate invoiceDate,
            LocalDate dueDate,
            String currency,
            BigDecimal grandTotal,
            DuplicateStatus duplicateStatus,
            UUID duplicateMatchInvoiceId,
            int validationPassedCount,
            int validationWarningCount,
            int validationFailCount,
            String uploadedBy,
            Instant createdAt,
            Instant updatedAt
    ) {}

    public record InvoiceDetailDto(
            UUID id,
            String originalFilename,
            String contentType,
            long fileSizeBytes,
            String fileSha256,
            String storageMode,
            boolean previewAvailable,
            InvoiceStatus status,
            String uploadedBy,
            String uploadNotes,
            String vendorName,
            String vendorAddress,
            String vendorTaxId,
            String invoiceNumber,
            LocalDate invoiceDate,
            LocalDate dueDate,
            String currency,
            String purchaseOrderNumber,
            BigDecimal subtotal,
            BigDecimal taxRate,
            BigDecimal taxAmount,
            BigDecimal discountAmount,
            BigDecimal grandTotal,
            List<LineItemDto> lineItems,
            String aiModel,
            String extractionNotes,
            List<String> evidenceSnippets,
            JsonNode rawExtraction,
            String extractionError,
            List<ValidationRuleResult> validationResults,
            int validationPassedCount,
            int validationWarningCount,
            int validationFailCount,
            DuplicateStatus duplicateStatus,
            UUID duplicateMatchInvoiceId,
            DuplicateCheckResult duplicateDetails,
            String reviewedBy,
            String reviewComment,
            Instant reviewedAt,
            Instant createdAt,
            Instant updatedAt
    ) {}

    public record PagedInvoicesResponse(
            List<InvoiceSummaryDto> content,
            int page,
            int size,
            long totalElements,
            int totalPages
    ) {}
}
