package com.invoiceguard.invoice;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.invoiceguard.audit.ActorType;
import com.invoiceguard.audit.AuditEventType;
import com.invoiceguard.audit.AuditService;
import com.invoiceguard.config.GlobalExceptionHandler.BadRequestException;
import com.invoiceguard.config.GlobalExceptionHandler.ResourceNotFoundException;
import com.invoiceguard.config.InvoiceGuardProperties;
import com.invoiceguard.duplicate.DuplicateCheckResult;
import com.invoiceguard.duplicate.DuplicateDetectionService;
import com.invoiceguard.extraction.ExtractionWorkflowService;
import com.invoiceguard.extraction.FileValidationUtils;
import com.invoiceguard.invoice.InvoiceDtos.*;
import com.invoiceguard.validation.ValidationRuleResult;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.*;

@Service
public class InvoiceService {

    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            "createdAt", "vendorName", "invoiceNumber", "invoiceDate", "dueDate", "grandTotal", "status"
    );

    private final InvoiceRepository invoiceRepository;
    private final DuplicateDetectionService duplicateDetectionService;
    private final ExtractionWorkflowService extractionWorkflowService;
    private final AuditService auditService;
    private final InMemoryDocumentPreviewStore previewStore;
    private final InvoiceGuardProperties properties;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactionTemplate;

    public InvoiceService(InvoiceRepository invoiceRepository,
                          DuplicateDetectionService duplicateDetectionService,
                          ExtractionWorkflowService extractionWorkflowService,
                          AuditService auditService,
                          InMemoryDocumentPreviewStore previewStore,
                          InvoiceGuardProperties properties,
                          ObjectMapper objectMapper,
                          TransactionTemplate transactionTemplate) {
        this.invoiceRepository = invoiceRepository;
        this.duplicateDetectionService = duplicateDetectionService;
        this.extractionWorkflowService = extractionWorkflowService;
        this.auditService = auditService;
        this.previewStore = previewStore;
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.transactionTemplate = transactionTemplate;
    }

    public InvoiceDetailDto uploadInvoice(MultipartFile file,
                                          String uploadedBy,
                                          String notes,
                                          boolean sync,
                                          String simulateFailure) {
        FileValidationUtils.ValidatedFile validated = FileValidationUtils.validateAndRead(file, properties.getMaxUploadMb());
        String actor = (uploadedBy == null || uploadedBy.isBlank()) ? "AP Clerk" : uploadedBy.trim();

        UUID invoiceId = transactionTemplate.execute(txStatus -> {
            DuplicateCheckResult fileDup = duplicateDetectionService.checkExactFileDuplicate(validated.sha256());

            InvoiceEntity entity = new InvoiceEntity();
            entity.setOriginalFilename(validated.originalFilename());
            entity.setContentType(validated.canonicalMimeType());
            entity.setFileSizeBytes(validated.bytes().length);
            entity.setFileSha256(validated.sha256());
            entity.setStorageMode("TEMPORARY_IN_MEMORY");
            entity.setStatus(InvoiceStatus.UPLOADED);
            entity.setUploadedBy(actor);
            entity.setUploadNotes(notes != null && !notes.isBlank() ? notes.trim() : null);

            if (fileDup.duplicateStatus() == DuplicateStatus.EXACT_FILE) {
                entity.setDuplicateStatus(DuplicateStatus.EXACT_FILE);
                entity.setDuplicateMatchInvoiceId(fileDup.matchedInvoiceId());
                try {
                    entity.setDuplicateDetailsJson(objectMapper.writeValueAsString(fileDup));
                } catch (JsonProcessingException ignored) {
                }
            } else {
                entity.setDuplicateStatus(DuplicateStatus.NONE);
            }

            InvoiceEntity saved = invoiceRepository.save(entity);

            auditService.recordEvent(
                    saved.getId(),
                    AuditEventType.INVOICE_UPLOADED,
                    ActorType.CLERK,
                    actor,
                    "Uploaded " + validated.originalFilename() + " (" + validated.bytes().length + " bytes).",
                    Map.of(
                            "filename", validated.originalFilename(),
                            "contentType", validated.canonicalMimeType(),
                            "fileSizeBytes", validated.bytes().length,
                            "sha256", validated.sha256(),
                            "storageMode", "TEMPORARY_IN_MEMORY"
                    )
            );

            if (fileDup.duplicateStatus() == DuplicateStatus.EXACT_FILE) {
                auditService.recordEvent(
                        saved.getId(),
                        AuditEventType.DUPLICATE_DETECTED,
                        ActorType.SYSTEM,
                        "Duplicate Engine (Layer 1)",
                        fileDup.reason(),
                        fileDup
                );
            }
            return saved.getId();
        });

        previewStore.put(invoiceId, validated.bytes(), validated.canonicalMimeType(), validated.originalFilename());

        if (sync) {
            extractionWorkflowService.processSync(invoiceId, validated.bytes(), validated.canonicalMimeType(), simulateFailure);
        } else {
            extractionWorkflowService.processAsync(invoiceId, validated.bytes(), validated.canonicalMimeType(), simulateFailure);
        }

        return getInvoiceDetail(invoiceId);
    }

    public InvoiceDetailDto retryExtraction(UUID id) {
        InvoiceEntity inv = invoiceRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice not found: " + id));
        if (inv.getStatus() != InvoiceStatus.FAILED) {
            throw new BadRequestException("Extraction retry is only available when invoice status is FAILED.");
        }
        InMemoryDocumentPreviewStore.StoredDocument doc = previewStore.get(id)
                .orElseThrow(() -> new BadRequestException("Temporary document bytes are no longer in memory (for example after a server restart). Please re-upload the invoice file or proceed with manual entry."));

        extractionWorkflowService.processAsync(id, doc.bytes(), doc.contentType(), null);
        return getInvoiceDetail(id);
    }

    @Transactional(readOnly = true)
    public PagedInvoicesResponse listInvoices(String search,
                                              InvoiceStatus status,
                                              LocalDate fromDate,
                                              LocalDate toDate,
                                              String sortBy,
                                              String sortDir,
                                              int page,
                                              int size) {
        String safeSort = ALLOWED_SORT_FIELDS.contains(sortBy) ? sortBy : "createdAt";
        Sort.Direction direction = "asc".equalsIgnoreCase(sortDir) ? Sort.Direction.ASC : Sort.Direction.DESC;
        PageRequest pageable = PageRequest.of(
                Math.max(0, page),
                Math.min(100, Math.max(1, size)),
                Sort.by(direction, safeSort)
        );

        Specification<InvoiceEntity> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(cb.coalesce(root.get("vendorName"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("invoiceNumber"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("originalFilename"), "")), pattern)
                ));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (fromDate != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("invoiceDate"), fromDate));
            }
            if (toDate != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("invoiceDate"), toDate));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<InvoiceEntity> result = invoiceRepository.findAll(spec, pageable);
        List<InvoiceSummaryDto> content = result.getContent().stream().map(this::toSummaryDto).toList();
        return new PagedInvoicesResponse(content, result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    public InvoiceDetailDto getInvoiceDetail(UUID id) {
        return transactionTemplate.execute(status -> {
            InvoiceEntity inv = invoiceRepository.findById(id)
                    .orElseThrow(() -> new ResourceNotFoundException("Invoice not found: " + id));
            return toDetailDto(inv);
        });
    }

    public InMemoryDocumentPreviewStore.StoredDocument getPreviewDocument(UUID id) {
        if (!invoiceRepository.existsById(id)) {
            throw new ResourceNotFoundException("Invoice not found: " + id);
        }
        return previewStore.get(id)
                .orElseThrow(() -> new ResourceNotFoundException("Temporary document preview is not available in active memory."));
    }

    public InvoiceSummaryDto toSummaryDto(InvoiceEntity inv) {
        return new InvoiceSummaryDto(
                inv.getId(),
                inv.getOriginalFilename(),
                inv.getContentType(),
                inv.getFileSizeBytes(),
                inv.getStatus(),
                inv.getVendorName(),
                inv.getInvoiceNumber(),
                inv.getInvoiceDate(),
                inv.getDueDate(),
                inv.getCurrency(),
                inv.getGrandTotal(),
                inv.getDuplicateStatus(),
                inv.getDuplicateMatchInvoiceId(),
                inv.getValidationPassedCount(),
                inv.getValidationWarningCount(),
                inv.getValidationFailCount(),
                inv.getUploadedBy(),
                inv.getCreatedAt(),
                inv.getUpdatedAt()
        );
    }

    public InvoiceDetailDto toDetailDto(InvoiceEntity inv) {
        List<LineItemDto> items = inv.getLineItems().stream()
                .map(li -> new LineItemDto(
                        li.getId(),
                        li.getLineIndex(),
                        li.getDescription(),
                        li.getQuantity(),
                        li.getUnitPrice(),
                        li.getTaxRate(),
                        li.getTaxAmount(),
                        li.getLineTotal()
                ))
                .toList();

        List<String> snippets = parseJson(inv.getEvidenceSnippetsJson(), new TypeReference<>() {}, List.of());
        List<ValidationRuleResult> validations = parseJson(inv.getValidationResultsJson(), new TypeReference<>() {}, List.of());
        DuplicateCheckResult dupDetails = parseJson(inv.getDuplicateDetailsJson(), new TypeReference<>() {}, null);
        JsonNode rawNode = parseJsonNode(inv.getRawExtractionJson());

        return new InvoiceDetailDto(
                inv.getId(),
                inv.getOriginalFilename(),
                inv.getContentType(),
                inv.getFileSizeBytes(),
                inv.getFileSha256(),
                inv.getStorageMode(),
                previewStore.contains(inv.getId()),
                inv.getStatus(),
                inv.getUploadedBy(),
                inv.getUploadNotes(),
                inv.getVendorName(),
                inv.getVendorAddress(),
                inv.getVendorTaxId(),
                inv.getInvoiceNumber(),
                inv.getInvoiceDate(),
                inv.getDueDate(),
                inv.getCurrency(),
                inv.getPurchaseOrderNumber(),
                inv.getSubtotal(),
                inv.getTaxRate(),
                inv.getTaxAmount(),
                inv.getDiscountAmount(),
                inv.getGrandTotal(),
                items,
                inv.getAiModel(),
                inv.getExtractionNotes(),
                snippets,
                rawNode,
                inv.getExtractionError(),
                validations,
                inv.getValidationPassedCount(),
                inv.getValidationWarningCount(),
                inv.getValidationFailCount(),
                inv.getDuplicateStatus(),
                inv.getDuplicateMatchInvoiceId(),
                dupDetails,
                inv.getReviewedBy(),
                inv.getReviewComment(),
                inv.getReviewedAt(),
                inv.getCreatedAt(),
                inv.getUpdatedAt()
        );
    }

    private <T> T parseJson(String json, TypeReference<T> ref, T fallback) {
        if (json == null || json.isBlank()) return fallback;
        try {
            return objectMapper.readValue(json, ref);
        } catch (JsonProcessingException e) {
            return fallback;
        }
    }

    private JsonNode parseJsonNode(String json) {
        if (json == null || json.isBlank()) return null;
        try {
            return objectMapper.readTree(json);
        } catch (JsonProcessingException e) {
            return null;
        }
    }
}
