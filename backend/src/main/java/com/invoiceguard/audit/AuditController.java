package com.invoiceguard.audit;

import com.invoiceguard.config.GlobalExceptionHandler.ResourceNotFoundException;
import com.invoiceguard.invoice.InvoiceRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.Page;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@Tag(name = "Audit", description = "Immutable audit trail endpoints")
public class AuditController {

    private final AuditService auditService;
    private final InvoiceRepository invoiceRepository;

    public AuditController(AuditService auditService, InvoiceRepository invoiceRepository) {
        this.auditService = auditService;
        this.invoiceRepository = invoiceRepository;
    }

    @GetMapping("/api/invoices/{id}/audit")
    @Operation(summary = "Get chronological audit events for an invoice")
    public List<AuditService.AuditEventDto> getInvoiceAudit(@PathVariable UUID id) {
        if (!invoiceRepository.existsById(id)) {
            throw new ResourceNotFoundException("Invoice not found: " + id);
        }
        return auditService.getInvoiceAuditTrail(id);
    }

    @GetMapping("/api/audit")
    @Operation(summary = "Search global append-only audit log across all invoices")
    public Page<AuditService.AuditEventDto> searchAuditLog(
            @RequestParam(required = false) AuditEventType eventType,
            @RequestParam(required = false) ActorType actorType,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        return auditService.searchAuditTrail(eventType, actorType, search, page, size);
    }
}
