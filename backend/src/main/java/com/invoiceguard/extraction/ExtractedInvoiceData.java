package com.invoiceguard.extraction;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record ExtractedInvoiceData(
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
        List<ExtractedLineItem> lineItems,
        String extractionNotes,
        List<String> evidenceSnippets
) {
    public record ExtractedLineItem(
            String description,
            BigDecimal quantity,
            BigDecimal unitPrice,
            BigDecimal taxRate,
            BigDecimal taxAmount,
            BigDecimal lineTotal
    ) {}
}
