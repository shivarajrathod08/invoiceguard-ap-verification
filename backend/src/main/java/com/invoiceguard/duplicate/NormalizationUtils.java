package com.invoiceguard.duplicate;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Set;

/**
 * Deterministic normalization utilities for supplier identity and invoice numbers.
 */
public final class NormalizationUtils {

    private static final Set<String> LEGAL_SUFFIXES = Set.of(
            "ltd", "limited", "inc", "incorporated", "corp", "corporation",
            "llc", "llp", "co", "company", "pty", "plc", "gmbh", "sarl"
    );

    private NormalizationUtils() {}

    /**
     * Normalizes vendor names by NFKC-normalizing Unicode, lowercasing, stripping apostrophes,
     * replacing punctuation/Unicode spaces with spaces, collapsing whitespace,
     * and stripping trailing corporate legal suffixes.
     */
    public static String normalizeVendorName(String vendorName) {
        if (vendorName == null || vendorName.isBlank()) {
            return null;
        }
        String unicodeNormalized = Normalizer.normalize(vendorName, Normalizer.Form.NFKC);
        String cleaned = unicodeNormalized.toLowerCase(Locale.ROOT)
                .replaceAll("['’`]", "")
                .replaceAll("[^a-z0-9\\p{Z}\\s]", " ")
                .replaceAll("[\\p{Z}\\s]+", " ")
                .trim();
        if (cleaned.isEmpty()) {
            return null;
        }
        String[] tokens = cleaned.split(" ");
        int end = tokens.length;
        while (end > 1 && LEGAL_SUFFIXES.contains(tokens[end - 1])) {
            end--;
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < end; i++) {
            if (i > 0) sb.append(' ');
            sb.append(tokens[i]);
        }
        String result = sb.toString().trim();
        return result.isEmpty() ? null : result;
    }

    /**
     * Normalizes invoice numbers for duplicate matching by NFKC-normalizing Unicode, uppercasing,
     * and stripping whitespace and separators (ASCII/Unicode dashes, slashes, hashes, dots),
     * while preserving leading zeros.
     */
    public static String normalizeInvoiceNumber(String invoiceNumber) {
        if (invoiceNumber == null || invoiceNumber.isBlank()) {
            return null;
        }
        String unicodeNormalized = Normalizer.normalize(invoiceNumber, Normalizer.Form.NFKC);
        String normalized = unicodeNormalized.toUpperCase(Locale.ROOT)
                .replaceAll("[\\p{Z}\\s\\p{Pd}_/#.:]+", "")
                .trim();
        return normalized.isEmpty() ? null : normalized;
    }
}
