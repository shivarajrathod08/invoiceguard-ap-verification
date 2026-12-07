package com.invoiceguard.invoice;

public enum InvoiceStatus {
    UPLOADED,
    PROCESSING,
    READY_FOR_REVIEW,
    NEEDS_REVIEW,
    FAILED,
    VERIFIED,
    REJECTED
}
