package com.invoiceguard.review;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class ReviewDtos {

    private ReviewDtos() {}

    public enum ReviewDecision {
        VERIFY,
        REJECT
    }

    public record LineItemUpdateDto(
            String description,
            BigDecimal quantity,
            BigDecimal unitPrice,
            BigDecimal taxRate,
            BigDecimal taxAmount,
            BigDecimal lineTotal
    ) {}

    public record InvoiceUpdateRequest(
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
            @Valid List<LineItemUpdateDto> lineItems,
            String editedBy,
            String editNote
    ) {}

    public record InvoiceReviewRequest(
            @NotNull(message = "Review decision (VERIFY or REJECT) is required.")
            ReviewDecision decision,
            String reviewerName,
            String comment
    ) {}
}
