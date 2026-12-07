package com.invoiceguard.review;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.invoiceguard.audit.ActorType;
import com.invoiceguard.audit.AuditEventType;
import com.invoiceguard.audit.AuditService;
import com.invoiceguard.config.GlobalExceptionHandler.BadRequestException;
import com.invoiceguard.config.GlobalExceptionHandler.ResourceNotFoundException;
import com.invoiceguard.duplicate.DuplicateCheckResult;
import com.invoiceguard.duplicate.DuplicateDetectionService;
import com.invoiceguard.invoice.*;
import com.invoiceguard.review.ReviewDtos.*;
import com.invoiceguard.validation.FinancialValidationEngine;
import com.invoiceguard.validation.ValidationSummary;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

@Service
public class ReviewService {

    private final InvoiceRepository invoiceRepository;
    private final FinancialValidationEngine validationEngine;
    private final DuplicateDetectionService duplicateDetectionService;
    private final AuditService auditService;
    private final InvoiceService invoiceService;
    private final ObjectMapper objectMapper;

    public ReviewService(InvoiceRepository invoiceRepository,
                         FinancialValidationEngine validationEngine,
                         DuplicateDetectionService duplicateDetectionService,
                         AuditService auditService,
                         InvoiceService invoiceService,
                         ObjectMapper objectMapper) {
        this.invoiceRepository = invoiceRepository;
        this.validationEngine = validationEngine;
        this.duplicateDetectionService = duplicateDetectionService;
        this.auditService = auditService;
        this.invoiceService = invoiceService;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public InvoiceDtos.InvoiceDetailDto updateAndRevalidate(UUID id, InvoiceUpdateRequest req) {
        InvoiceEntity inv = invoiceRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice not found: " + id));

        if (inv.getStatus() == InvoiceStatus.UPLOADED || inv.getStatus() == InvoiceStatus.PROCESSING) {
            throw new BadRequestException("Cannot edit invoice fields while extraction is still in progress.");
        }

        Map<String, Map<String, Object>> diffs = new LinkedHashMap<>();
        recordDiff(diffs, "vendorName", trimToNull(inv.getVendorName()), trimToNull(req.vendorName()));
        recordDiff(diffs, "vendorAddress", trimToNull(inv.getVendorAddress()), trimToNull(req.vendorAddress()));
        recordDiff(diffs, "vendorTaxId", trimToNull(inv.getVendorTaxId()), trimToNull(req.vendorTaxId()));
        recordDiff(diffs, "invoiceNumber", trimToNull(inv.getInvoiceNumber()), trimToNull(req.invoiceNumber()));
        recordDiff(diffs, "invoiceDate", inv.getInvoiceDate(), req.invoiceDate());
        recordDiff(diffs, "dueDate", inv.getDueDate(), req.dueDate());
        recordDiff(diffs, "currency", normalizeCurrency(inv.getCurrency()), normalizeCurrency(req.currency()));
        recordDiff(diffs, "purchaseOrderNumber", trimToNull(inv.getPurchaseOrderNumber()), trimToNull(req.purchaseOrderNumber()));
        recordDiff(diffs, "subtotal", inv.getSubtotal(), req.subtotal());
        recordDiff(diffs, "taxRate", inv.getTaxRate(), req.taxRate());
        recordDiff(diffs, "taxAmount", inv.getTaxAmount(), req.taxAmount());
        recordDiff(diffs, "discountAmount", inv.getDiscountAmount(), req.discountAmount());
        recordDiff(diffs, "grandTotal", inv.getGrandTotal(), req.grandTotal());

        if (req.lineItems() != null) {
            recordLineItemDiffs(diffs, inv.getLineItems(), req.lineItems());
        }

        if (diffs.isEmpty()) {
            // Do not record a FIELD_CORRECTED event or wipe prior review state when nothing changed.
            return invoiceService.toDetailDto(inv);
        }

        inv.setVendorName(trimToNull(req.vendorName()));
        inv.setVendorAddress(trimToNull(req.vendorAddress()));
        inv.setVendorTaxId(trimToNull(req.vendorTaxId()));
        inv.setInvoiceNumber(trimToNull(req.invoiceNumber()));
        inv.setInvoiceDate(req.invoiceDate());
        inv.setDueDate(req.dueDate());
        inv.setCurrency(normalizeCurrency(req.currency()));
        inv.setPurchaseOrderNumber(trimToNull(req.purchaseOrderNumber()));
        inv.setSubtotal(req.subtotal());
        inv.setTaxRate(req.taxRate());
        inv.setTaxAmount(req.taxAmount());
        inv.setDiscountAmount(req.discountAmount());
        inv.setGrandTotal(req.grandTotal());

        if (req.lineItems() != null) {
            List<InvoiceLineItemEntity> updatedItems = new ArrayList<>();
            for (LineItemUpdateDto itemDto : req.lineItems()) {
                InvoiceLineItemEntity li = new InvoiceLineItemEntity();
                li.setDescription(trimToNull(itemDto.description()));
                li.setQuantity(itemDto.quantity());
                li.setUnitPrice(itemDto.unitPrice());
                li.setTaxRate(itemDto.taxRate());
                li.setTaxAmount(itemDto.taxAmount());
                li.setLineTotal(itemDto.lineTotal());
                updatedItems.add(li);
            }
            inv.replaceLineItems(updatedItems);
        }

        // Clear prior extraction error once clerk manually supplies/corrects data
        inv.setExtractionError(null);

        String editor = (req.editedBy() == null || req.editedBy().isBlank()) ? "AP Clerk" : req.editedBy().trim();
        List<String> changedFields = List.copyOf(diffs.keySet());
        Map<String, Object> auditDetails = new LinkedHashMap<>();
        auditDetails.put("changedFieldCount", changedFields.size());
        auditDetails.put("changedFields", changedFields);
        auditDetails.put("changes", diffs);
        if (req.editNote() != null && !req.editNote().isBlank()) {
            auditDetails.put("note", req.editNote().trim());
        }

        auditService.recordEvent(
                inv.getId(),
                AuditEventType.FIELD_CORRECTED,
                ActorType.CLERK,
                editor,
                "Updated " + changedFields.size() + " field(s) (" + String.join(", ", changedFields) + ") and re-ran validation.",
                auditDetails
        );

        // Re-evaluate duplicate status & validation rules
        DuplicateStatus previousDupStatus = inv.getDuplicateStatus();
        UUID previousMatchId = inv.getDuplicateMatchInvoiceId();
        DuplicateCheckResult dupResult = duplicateDetectionService.evaluatePostExtractionDuplicates(inv);
        inv.setDuplicateStatus(dupResult.duplicateStatus());
        inv.setDuplicateMatchInvoiceId(dupResult.matchedInvoiceId());
        try {
            inv.setDuplicateDetailsJson(objectMapper.writeValueAsString(dupResult));
        } catch (JsonProcessingException ignored) {
        }
        if (dupResult.duplicateStatus() != DuplicateStatus.NONE
                && (dupResult.duplicateStatus() != previousDupStatus
                || !Objects.equals(previousMatchId, dupResult.matchedInvoiceId()))) {
            auditService.recordEvent(
                    inv.getId(),
                    AuditEventType.DUPLICATE_DETECTED,
                    ActorType.SYSTEM,
                    "Duplicate Engine",
                    dupResult.reason(),
                    dupResult
            );
        }

        ValidationSummary validation = validationEngine.validate(inv);
        inv.setValidationPassedCount(validation.passedCount());
        inv.setValidationWarningCount(validation.warningCount());
        inv.setValidationFailCount(validation.failCount());
        try {
            inv.setValidationResultsJson(objectMapper.writeValueAsString(validation.results()));
        } catch (JsonProcessingException ignored) {
        }

        auditService.recordEvent(
                inv.getId(),
                AuditEventType.VALIDATION_COMPLETED,
                ActorType.SYSTEM,
                "Validation Engine",
                String.format("Re-validation after clerk edit: %d passed, %d warning(s), %d failed.",
                        validation.passedCount(), validation.warningCount(), validation.failCount()),
                Map.of(
                        "passedCount", validation.passedCount(),
                        "warningCount", validation.warningCount(),
                        "failCount", validation.failCount()
                )
        );

        boolean requiresHumanAttention = validation.hasIssues() || dupResult.duplicateStatus() != DuplicateStatus.NONE;
        inv.setStatus(requiresHumanAttention ? InvoiceStatus.NEEDS_REVIEW : InvoiceStatus.READY_FOR_REVIEW);
        // Editing fields invalidates any prior verification/rejection until explicitly reviewed again
        inv.setReviewedBy(null);
        inv.setReviewComment(null);
        inv.setReviewedAt(null);

        InvoiceEntity saved = invoiceRepository.save(inv);
        return invoiceService.toDetailDto(saved);
    }

    @Transactional
    public InvoiceDtos.InvoiceDetailDto submitReviewDecision(UUID id, InvoiceReviewRequest req) {
        InvoiceEntity inv = invoiceRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice not found: " + id));

        if (inv.getStatus() == InvoiceStatus.UPLOADED || inv.getStatus() == InvoiceStatus.PROCESSING) {
            throw new BadRequestException("Cannot record a review decision while the invoice is still processing.");
        }

        String reviewer = (req.reviewerName() == null || req.reviewerName().isBlank())
                ? "AP Clerk"
                : req.reviewerName().trim();
        String comment = req.comment() != null ? req.comment().trim() : "";

        if (req.decision() == ReviewDecision.REJECT) {
            if (comment.isEmpty()) {
                throw new BadRequestException("A rejection reason/comment is required when rejecting an invoice.");
            }
            inv.setStatus(InvoiceStatus.REJECTED);
            inv.setReviewedBy(reviewer);
            inv.setReviewComment(comment);
            inv.setReviewedAt(Instant.now());
            InvoiceEntity saved = invoiceRepository.save(inv);

            auditService.recordEvent(
                    saved.getId(),
                    AuditEventType.INVOICE_REJECTED,
                    ActorType.CLERK,
                    reviewer,
                    "Invoice rejected by clerk: " + comment,
                    Map.of(
                            "decision", "REJECT",
                            "comment", comment,
                            "duplicateStatus", saved.getDuplicateStatus().name()
                    )
            );
            return invoiceService.toDetailDto(saved);
        }

        // VERIFY decision
        if (inv.getStatus() == InvoiceStatus.FAILED) {
            throw new BadRequestException("Cannot verify an invoice in FAILED extraction state. Save manual corrections first.");
        }
        if (inv.getVendorName() == null || inv.getInvoiceNumber() == null || inv.getGrandTotal() == null) {
            throw new BadRequestException("Vendor name, invoice number, and grand total must be present before verification.");
        }
        boolean hasDuplicateFlag = inv.getDuplicateStatus() != DuplicateStatus.NONE;
        boolean hasCriticalFlag = inv.getValidationFailCount() > 0 || hasDuplicateFlag;
        if (hasCriticalFlag && comment.isEmpty()) {
            throw new BadRequestException("An explicit reviewer audit comment explaining the override is required when verifying an invoice with validation failures or duplicate flags.");
        }
        if (hasDuplicateFlag && (req.reviewerName() == null || req.reviewerName().isBlank())) {
            throw new BadRequestException("Explicit reviewer identity is required when verifying a flagged duplicate invoice.");
        }

        inv.setStatus(InvoiceStatus.VERIFIED);
        inv.setReviewedBy(reviewer);
        inv.setReviewComment(comment.isEmpty() ? "Verified for downstream AP processing (payment not authorized)." : comment);
        inv.setReviewedAt(Instant.now());
        InvoiceEntity saved = invoiceRepository.save(inv);

        Map<String, Object> verifyDetails = new LinkedHashMap<>();
        verifyDetails.put("decision", "VERIFY");
        verifyDetails.put("paymentAuthorized", false);
        verifyDetails.put("comment", saved.getReviewComment());
        verifyDetails.put("grandTotal", saved.getGrandTotal());
        verifyDetails.put("currency", saved.getCurrency() != null ? saved.getCurrency() : "UNSPECIFIED");
        if (hasDuplicateFlag) {
            verifyDetails.put("duplicateOverride", true);
            verifyDetails.put("duplicateStatus", saved.getDuplicateStatus().name());
            verifyDetails.put("duplicateMatchInvoiceId", saved.getDuplicateMatchInvoiceId());
        }

        auditService.recordEvent(
                saved.getId(),
                AuditEventType.INVOICE_VERIFIED,
                ActorType.CLERK,
                reviewer,
                "Invoice verified for further AP processing (payment NOT executed)." + (comment.isEmpty() ? "" : " Note: " + comment),
                verifyDetails
        );
        return invoiceService.toDetailDto(saved);
    }

    private void recordLineItemDiffs(Map<String, Map<String, Object>> diffs,
                                     List<InvoiceLineItemEntity> oldItems,
                                     List<LineItemUpdateDto> newItems) {
        int oldCount = oldItems != null ? oldItems.size() : 0;
        int newCount = newItems != null ? newItems.size() : 0;
        if (oldCount != newCount) {
            recordDiff(diffs, "lineItemCount", oldCount, newCount);
        }
        int max = Math.max(oldCount, newCount);
        for (int i = 0; i < max; i++) {
            InvoiceLineItemEntity oldItem = i < oldCount ? oldItems.get(i) : null;
            LineItemUpdateDto newItem = i < newCount ? newItems.get(i) : null;
            String prefix = "lineItems[" + i + "]";
            recordDiff(diffs, prefix + ".description",
                    oldItem != null ? trimToNull(oldItem.getDescription()) : null,
                    newItem != null ? trimToNull(newItem.description()) : null);
            recordDiff(diffs, prefix + ".quantity",
                    oldItem != null ? oldItem.getQuantity() : null,
                    newItem != null ? newItem.quantity() : null);
            recordDiff(diffs, prefix + ".unitPrice",
                    oldItem != null ? oldItem.getUnitPrice() : null,
                    newItem != null ? newItem.unitPrice() : null);
            recordDiff(diffs, prefix + ".taxRate",
                    oldItem != null ? oldItem.getTaxRate() : null,
                    newItem != null ? newItem.taxRate() : null);
            recordDiff(diffs, prefix + ".taxAmount",
                    oldItem != null ? oldItem.getTaxAmount() : null,
                    newItem != null ? newItem.taxAmount() : null);
            recordDiff(diffs, prefix + ".lineTotal",
                    oldItem != null ? oldItem.getLineTotal() : null,
                    newItem != null ? newItem.lineTotal() : null);
        }
    }

    private void recordDiff(Map<String, Map<String, Object>> diffs, String field, Object oldVal, Object newVal) {
        if (oldVal instanceof BigDecimal ob && newVal instanceof BigDecimal nb) {
            if (ob.compareTo(nb) == 0) return;
        } else if (Objects.equals(oldVal, newVal)) {
            return;
        }
        Map<String, Object> pair = new LinkedHashMap<>();
        pair.put("old", oldVal);
        pair.put("new", newVal);
        diffs.put(field, pair);
    }

    private String trimToNull(String val) {
        if (val == null) return null;
        String t = val.trim();
        return t.isEmpty() ? null : t;
    }

    private String normalizeCurrency(String val) {
        String t = trimToNull(val);
        return t == null ? null : t.toUpperCase(Locale.ROOT);
    }
}
