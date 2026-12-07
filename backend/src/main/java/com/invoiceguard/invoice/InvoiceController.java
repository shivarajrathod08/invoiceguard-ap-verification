package com.invoiceguard.invoice;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequestMapping("/api/invoices")
@Tag(name = "Invoices", description = "Upload, inspect, search, and preview supplier invoices")
public class InvoiceController {

    private final InvoiceService invoiceService;

    public InvoiceController(InvoiceService invoiceService) {
        this.invoiceService = invoiceService;
    }

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Upload a supplier invoice (PDF/PNG/JPG) and trigger AI extraction, validation, and duplicate detection")
    public InvoiceDtos.InvoiceDetailDto uploadInvoice(
            @RequestPart("file") MultipartFile file,
            @RequestParam(value = "uploadedBy", required = false) String uploadedBy,
            @RequestParam(value = "notes", required = false) String notes,
            @RequestParam(value = "sync", defaultValue = "false") boolean sync,
            @RequestParam(value = "simulateFailure", required = false) String simulateFailure) {
        return invoiceService.uploadInvoice(file, uploadedBy, notes, sync, simulateFailure);
    }

    @GetMapping
    @Operation(summary = "List invoices with search, status filter, date range filter, sorting, and pagination")
    public InvoiceDtos.PagedInvoicesResponse listInvoices(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) InvoiceStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDir,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return invoiceService.listInvoices(search, status, fromDate, toDate, sortBy, sortDir, page, size);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Retrieve complete invoice details, extracted fields, validation results, and duplicate alerts")
    public InvoiceDtos.InvoiceDetailDto getInvoice(@PathVariable UUID id) {
        return invoiceService.getInvoiceDetail(id);
    }

    @PostMapping("/{id}/retry-extraction")
    @Operation(summary = "Retry AI extraction for a FAILED invoice if temporary document bytes are still in memory")
    public InvoiceDtos.InvoiceDetailDto retryExtraction(@PathVariable UUID id) {
        return invoiceService.retryExtraction(id);
    }

    @GetMapping("/{id}/preview")
    @Operation(summary = "Stream transient in-memory document preview (PDF/image) if still available in active session")
    public ResponseEntity<byte[]> previewDocument(@PathVariable UUID id) {
        InMemoryDocumentPreviewStore.StoredDocument doc = invoiceService.getPreviewDocument(id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + doc.filename() + "\"")
                .contentType(MediaType.parseMediaType(doc.contentType()))
                .body(doc.bytes());
    }
}
