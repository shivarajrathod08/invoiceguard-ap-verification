package com.invoiceguard.review;

import com.invoiceguard.invoice.InvoiceDtos;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/invoices")
@Tag(name = "Review", description = "Human correction, re-validation, and review decision endpoints")
public class ReviewController {

    private final ReviewService reviewService;

    public ReviewController(ReviewService reviewService) {
        this.reviewService = reviewService;
    }

    @PutMapping("/{id}")
    @Operation(summary = "Save human corrections to extracted invoice fields/line items and re-run deterministic validation & duplicate checks")
    public InvoiceDtos.InvoiceDetailDto updateInvoice(
            @PathVariable UUID id,
            @Valid @RequestBody ReviewDtos.InvoiceUpdateRequest request) {
        return reviewService.updateAndRevalidate(id, request);
    }

    @PostMapping("/{id}/review")
    @Operation(summary = "Record explicit clerk review decision (VERIFY or REJECT). Never executes or authorizes payments.")
    public InvoiceDtos.InvoiceDetailDto reviewInvoice(
            @PathVariable UUID id,
            @Valid @RequestBody ReviewDtos.InvoiceReviewRequest request) {
        return reviewService.submitReviewDecision(id, request);
    }
}
