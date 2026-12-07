package com.invoiceguard.duplicate;

import com.invoiceguard.invoice.DuplicateStatus;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record DuplicateCheckResult(
        DuplicateStatus duplicateStatus,
        UUID matchedInvoiceId,
        String matchedInvoiceNumber,
        String matchedVendorName,
        String matchedInvoiceStatus,
        Instant matchedCreatedAt,
        List<String> matchingFields,
        String reason,
        String recommendedAction
) {}
