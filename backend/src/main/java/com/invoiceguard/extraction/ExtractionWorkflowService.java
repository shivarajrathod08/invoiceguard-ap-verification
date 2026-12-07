package com.invoiceguard.extraction;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.invoiceguard.audit.ActorType;
import com.invoiceguard.audit.AuditEventType;
import com.invoiceguard.audit.AuditService;
import com.invoiceguard.config.InvoiceGuardProperties;
import com.invoiceguard.duplicate.DuplicateCheckResult;
import com.invoiceguard.duplicate.DuplicateDetectionService;
import com.invoiceguard.invoice.*;
import com.invoiceguard.validation.FinancialValidationEngine;
import com.invoiceguard.validation.ValidationSummary;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Orchestrates asynchronous or synchronous extraction -> duplicate detection -> deterministic validation.
 */
@Service
public class ExtractionWorkflowService {

    private static final Logger log = LoggerFactory.getLogger(ExtractionWorkflowService.class);

    private final InvoiceRepository invoiceRepository;
    private final GeminiExtractionClient geminiClient;
    private final FinancialValidationEngine validationEngine;
    private final DuplicateDetectionService duplicateDetectionService;
    private final AuditService auditService;
    private final InvoiceGuardProperties properties;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactionTemplate;

    public ExtractionWorkflowService(InvoiceRepository invoiceRepository,
                                     GeminiExtractionClient geminiClient,
                                     FinancialValidationEngine validationEngine,
                                     DuplicateDetectionService duplicateDetectionService,
                                     AuditService auditService,
                                     InvoiceGuardProperties properties,
                                     ObjectMapper objectMapper,
                                     TransactionTemplate transactionTemplate) {
        this.invoiceRepository = invoiceRepository;
        this.geminiClient = geminiClient;
        this.validationEngine = validationEngine;
        this.duplicateDetectionService = duplicateDetectionService;
        this.auditService = auditService;
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.transactionTemplate = transactionTemplate;
    }

    @Async("invoiceExtractionExecutor")
    public void processAsync(UUID invoiceId, byte[] fileBytes, String mimeType, String simulatedFailure) {
        processSync(invoiceId, fileBytes, mimeType, simulatedFailure);
    }

    public void processSync(UUID invoiceId, byte[] fileBytes, String mimeType, String simulatedFailure) {
        // Phase 1: transition to PROCESSING
        Boolean started = transactionTemplate.execute(status -> {
            InvoiceEntity inv = invoiceRepository.findById(invoiceId).orElse(null);
            if (inv == null) return false;
            inv.setStatus(InvoiceStatus.PROCESSING);
            inv.setExtractionError(null);
            invoiceRepository.save(inv);
            auditService.recordEvent(
                    invoiceId,
                    AuditEventType.EXTRACTION_STARTED,
                    ActorType.SYSTEM,
                    "Gemini Extractor (" + properties.getGemini().getModel() + ")",
                    "Started multimodal invoice extraction.",
                    Map.of("model", properties.getGemini().getModel())
            );
            return true;
        });
        if (!Boolean.TRUE.equals(started)) return;

        // Optional development-only failure simulator (strictly disabled in production)
        if (simulatedFailure != null && !simulatedFailure.isBlank()
                && properties.isDevFailureSimulatorEnabled()
                && !properties.isProductionEnvironment()) {
            markFailed(invoiceId, "Simulated development extraction failure: " + simulatedFailure);
            return;
        }

        // Phase 2: Call Gemini outside DB transaction so we don't hold connections open
        ExtractionResultParser.ParsedExtraction parsed;
        try {
            parsed = geminiClient.extractInvoice(fileBytes, mimeType);
        } catch (Exception ex) {
            log.warn("Extraction failed for invoice {}: {}", invoiceId, ex.getMessage());
            markFailed(invoiceId, ex.getMessage());
            return;
        }

        // Phase 3: Persist extraction, run duplicate detection + deterministic validation atomically
        transactionTemplate.executeWithoutResult(status -> {
            InvoiceEntity inv = invoiceRepository.findById(invoiceId).orElse(null);
            if (inv == null) return;

            ExtractedInvoiceData data = parsed.data();
            inv.setVendorName(data.vendorName());
            inv.setVendorAddress(data.vendorAddress());
            inv.setVendorTaxId(data.vendorTaxId());
            inv.setInvoiceNumber(data.invoiceNumber());
            inv.setInvoiceDate(data.invoiceDate());
            inv.setDueDate(data.dueDate());
            inv.setCurrency(data.currency());
            inv.setPurchaseOrderNumber(data.purchaseOrderNumber());
            inv.setSubtotal(data.subtotal());
            inv.setTaxRate(data.taxRate());
            inv.setTaxAmount(data.taxAmount());
            inv.setDiscountAmount(data.discountAmount());
            inv.setGrandTotal(data.grandTotal());
            inv.setAiModel(properties.getGemini().getModel());
            inv.setExtractionNotes(data.extractionNotes());
            inv.setRawExtractionJson(parsed.sanitizedRawJson());
            inv.setExtractionError(null);

            try {
                inv.setEvidenceSnippetsJson(objectMapper.writeValueAsString(data.evidenceSnippets()));
            } catch (JsonProcessingException ignored) {
            }

            List<InvoiceLineItemEntity> entities = new ArrayList<>();
            if (data.lineItems() != null) {
                for (ExtractedInvoiceData.ExtractedLineItem item : data.lineItems()) {
                    InvoiceLineItemEntity li = new InvoiceLineItemEntity();
                    li.setDescription(item.description());
                    li.setQuantity(item.quantity());
                    li.setUnitPrice(item.unitPrice());
                    li.setTaxRate(item.taxRate());
                    li.setTaxAmount(item.taxAmount());
                    li.setLineTotal(item.lineTotal());
                    entities.add(li);
                }
            }
            inv.replaceLineItems(entities);

            auditService.recordEvent(
                    invoiceId,
                    AuditEventType.EXTRACTION_COMPLETED,
                    ActorType.SYSTEM,
                    "Gemini Extractor (" + properties.getGemini().getModel() + ")",
                    "Extracted invoice metadata and " + entities.size() + " line item(s).",
                    buildExtractionAuditSummary(data, entities.size())
            );

            // Multi-layer duplicate detection (advisory-locked & DB constraint backed)
            boolean wasAlreadyFileDup = inv.getDuplicateStatus() == DuplicateStatus.EXACT_FILE;
            DuplicateCheckResult dupResult = duplicateDetectionService.evaluatePostExtractionDuplicates(inv);
            inv.setDuplicateStatus(dupResult.duplicateStatus());
            inv.setDuplicateMatchInvoiceId(dupResult.matchedInvoiceId());
            try {
                inv.setDuplicateDetailsJson(objectMapper.writeValueAsString(dupResult));
            } catch (JsonProcessingException ignored) {
            }
            if (dupResult.duplicateStatus() != DuplicateStatus.NONE && !wasAlreadyFileDup) {
                auditService.recordEvent(
                        invoiceId,
                        AuditEventType.DUPLICATE_DETECTED,
                        ActorType.SYSTEM,
                        "Duplicate Engine",
                        dupResult.reason(),
                        dupResult
                );
            }

            // Deterministic financial validation
            ValidationSummary validation = validationEngine.validate(inv);
            inv.setValidationPassedCount(validation.passedCount());
            inv.setValidationWarningCount(validation.warningCount());
            inv.setValidationFailCount(validation.failCount());
            try {
                inv.setValidationResultsJson(objectMapper.writeValueAsString(validation.results()));
            } catch (JsonProcessingException ignored) {
            }

            auditService.recordEvent(
                    invoiceId,
                    AuditEventType.VALIDATION_COMPLETED,
                    ActorType.SYSTEM,
                    "Validation Engine",
                    String.format("Validation finished: %d passed, %d warning(s), %d failed.",
                            validation.passedCount(), validation.warningCount(), validation.failCount()),
                    Map.of(
                            "passedCount", validation.passedCount(),
                            "warningCount", validation.warningCount(),
                            "failCount", validation.failCount()
                    )
            );

            boolean requiresHumanAttention = validation.hasIssues() || dupResult.duplicateStatus() != DuplicateStatus.NONE;
            inv.setStatus(requiresHumanAttention ? InvoiceStatus.NEEDS_REVIEW : InvoiceStatus.READY_FOR_REVIEW);
            invoiceRepository.save(inv);
        });
    }

    private void markFailed(UUID invoiceId, String reason) {
        transactionTemplate.executeWithoutResult(status -> {
            InvoiceEntity inv = invoiceRepository.findById(invoiceId).orElse(null);
            if (inv == null) return;
            inv.setStatus(InvoiceStatus.FAILED);
            inv.setExtractionError(reason);
            invoiceRepository.save(inv);
            auditService.recordEvent(
                    invoiceId,
                    AuditEventType.EXTRACTION_FAILED,
                    ActorType.SYSTEM,
                    "Gemini Extractor",
                    "Extraction failed: " + reason,
                    Map.of("error", reason)
            );
        });
    }

    private Map<String, Object> buildExtractionAuditSummary(ExtractedInvoiceData data, int lineCount) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("vendorName", data.vendorName());
        m.put("invoiceNumber", data.invoiceNumber());
        m.put("grandTotal", data.grandTotal());
        m.put("currency", data.currency());
        m.put("lineItemCount", lineCount);
        return m;
    }
}
