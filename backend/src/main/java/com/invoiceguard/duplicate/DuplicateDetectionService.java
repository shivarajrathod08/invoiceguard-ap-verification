package com.invoiceguard.duplicate;

import com.invoiceguard.invoice.DuplicateStatus;
import com.invoiceguard.invoice.InvoiceEntity;
import com.invoiceguard.invoice.InvoiceRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Multi-layer duplicate detection engine:
 * Layer 1: Exact file SHA-256 hash
 * Layer 2: Normalized vendor + normalized invoice number (protected by PostgreSQL advisory lock + partial unique index)
 * Layer 3: Potential duplicate (same vendor + matching grand total or date/amount similarity)
 */
@Service
public class DuplicateDetectionService {

    private static final BigDecimal EXACT_AMOUNT_TOLERANCE = new BigDecimal("0.01");
    private static final BigDecimal PCT_AMOUNT_TOLERANCE = new BigDecimal("0.01");

    private final InvoiceRepository invoiceRepository;

    public DuplicateDetectionService(InvoiceRepository invoiceRepository) {
        this.invoiceRepository = invoiceRepository;
    }

    @Transactional
    public DuplicateCheckResult checkExactFileDuplicate(String sha256) {
        invoiceRepository.acquireAdvisoryLock("file:" + sha256);
        List<InvoiceEntity> matches = invoiceRepository.findCanonicalByFileSha256(sha256);
        if (!matches.isEmpty()) {
            InvoiceEntity match = matches.get(0);
            return new DuplicateCheckResult(
                    DuplicateStatus.EXACT_FILE,
                    match.getId(),
                    match.getInvoiceNumber(),
                    match.getVendorName(),
                    match.getStatus().name(),
                    match.getCreatedAt(),
                    List.of("File SHA-256 (" + sha256.substring(0, 12) + "...)"),
                    "Exact binary file duplicate: an identical file (matching SHA-256 checksum) was already submitted.",
                    "Compare with the existing invoice and reject this submission unless it is a documented reprocessing."
            );
        }
        return noneResult();
    }

    @Transactional
    public DuplicateCheckResult evaluatePostExtractionDuplicates(InvoiceEntity invoice) {
        // Layer 1 preserved if already flagged as EXACT_FILE
        if (invoice.getDuplicateStatus() == DuplicateStatus.EXACT_FILE && invoice.getDuplicateMatchInvoiceId() != null) {
            InvoiceEntity match = invoiceRepository.findById(invoice.getDuplicateMatchInvoiceId()).orElse(null);
            if (match != null) {
                return new DuplicateCheckResult(
                        DuplicateStatus.EXACT_FILE,
                        match.getId(),
                        match.getInvoiceNumber(),
                        match.getVendorName(),
                        match.getStatus().name(),
                        match.getCreatedAt(),
                        List.of("File SHA-256"),
                        "Exact binary file duplicate: an identical file (matching SHA-256 checksum) was already submitted.",
                        "Compare with the original submission and reject this duplicate."
                );
            }
        }

        String normVendor = NormalizationUtils.normalizeVendorName(invoice.getVendorName());
        String normInvNum = NormalizationUtils.normalizeInvoiceNumber(invoice.getInvoiceNumber());

        // Layer 2: Normalized Vendor + Invoice Number with PostgreSQL advisory lock
        // Note: Do NOT mutate invoice.normalizedVendorName / normalizedInvoiceNumber before queries run,
        // because Hibernate auto-flush would flush them while duplicateStatus is still NONE.
        if (normVendor != null && normInvNum != null) {
            invoiceRepository.acquireAdvisoryLock("identity:" + normVendor + "|" + normInvNum);
            List<InvoiceEntity> identityMatches = invoiceRepository.findIdentityMatchesByVendorAndInvoiceNumber(
                    normVendor, normInvNum, invoice.getId());
            if (!identityMatches.isEmpty()) {
                InvoiceEntity match = identityMatches.get(0);
                List<String> fields = new ArrayList<>();
                fields.add("Vendor Name (" + match.getVendorName() + ")");
                fields.add("Invoice Number (" + match.getInvoiceNumber() + ")");
                if (invoice.getGrandTotal() != null && match.getGrandTotal() != null
                        && invoice.getGrandTotal().subtract(match.getGrandTotal()).abs().compareTo(EXACT_AMOUNT_TOLERANCE) <= 0) {
                    fields.add("Grand Total (" + match.getGrandTotal().setScale(2, RoundingMode.HALF_UP) + ")");
                }
                invoice.setDuplicateStatus(DuplicateStatus.EXACT_IDENTITY);
                invoice.setNormalizedVendorName(normVendor);
                invoice.setNormalizedInvoiceNumber(normInvNum);
                String reason = match.getStatus() == com.invoiceguard.invoice.InvoiceStatus.REJECTED
                        ? "Normalized supplier name and invoice number match a previously rejected invoice."
                        : "Normalized supplier name and invoice number match an existing invoice (" + match.getStatus() + ").";
                String recommendedAction = match.getStatus() == com.invoiceguard.invoice.InvoiceStatus.REJECTED
                        ? "Verify whether this is an authorized corrected resubmission of the rejected invoice or reject again."
                        : "Verify whether this is a re-formatted duplicate submission of the same invoice and reject if already in AP.";
                return new DuplicateCheckResult(
                        DuplicateStatus.EXACT_IDENTITY,
                        match.getId(),
                        match.getInvoiceNumber(),
                        match.getVendorName(),
                        match.getStatus().name(),
                        match.getCreatedAt(),
                        fields,
                        reason,
                        recommendedAction
                );
            }
        }

        // Layer 3: Potential duplicate (same vendor + matching/similar amount or date)
        if (normVendor != null && invoice.getGrandTotal() != null) {
            BigDecimal tolerance = invoice.getGrandTotal().abs().multiply(PCT_AMOUNT_TOLERANCE).max(EXACT_AMOUNT_TOLERANCE);
            List<InvoiceEntity> candidates = invoiceRepository.findPotentialDuplicatesByVendorAndAmount(
                    normVendor, invoice.getGrandTotal(), tolerance, invoice.getId());
            for (InvoiceEntity candidate : candidates) {
                boolean exactAmount = invoice.getGrandTotal().subtract(candidate.getGrandTotal()).abs().compareTo(EXACT_AMOUNT_TOLERANCE) <= 0;
                boolean sameDate = invoice.getInvoiceDate() != null && Objects.equals(invoice.getInvoiceDate(), candidate.getInvoiceDate());
                if (exactAmount || sameDate) {
                    List<String> fields = new ArrayList<>();
                    fields.add("Vendor Name (" + candidate.getVendorName() + ")");
                    if (exactAmount) {
                        fields.add("Grand Total (" + candidate.getGrandTotal().setScale(2, RoundingMode.HALF_UP) + ")");
                    } else {
                        fields.add("Similar Grand Total (~" + candidate.getGrandTotal().setScale(2, RoundingMode.HALF_UP) + ")");
                    }
                    if (sameDate) {
                        fields.add("Invoice Date (" + candidate.getInvoiceDate() + ")");
                    }
                    invoice.setDuplicateStatus(DuplicateStatus.POTENTIAL);
                    invoice.setNormalizedVendorName(normVendor);
                    invoice.setNormalizedInvoiceNumber(normInvNum);
                    return new DuplicateCheckResult(
                            DuplicateStatus.POTENTIAL,
                            candidate.getId(),
                            candidate.getInvoiceNumber(),
                            candidate.getVendorName(),
                            candidate.getStatus().name(),
                            candidate.getCreatedAt(),
                            fields,
                            "Potential duplicate: same vendor with matching total/date under a different or missing invoice number.",
                            "Confirm with the requesting department whether this is a separate recurring charge or a duplicate bill."
                    );
                }
            }
        }

        invoice.setDuplicateStatus(DuplicateStatus.NONE);
        invoice.setNormalizedVendorName(normVendor);
        invoice.setNormalizedInvoiceNumber(normInvNum);
        return noneResult();
    }

    private DuplicateCheckResult noneResult() {
        return new DuplicateCheckResult(
                DuplicateStatus.NONE,
                null,
                null,
                null,
                null,
                null,
                List.of(),
                null,
                null
        );
    }
}
