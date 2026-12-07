package com.invoiceguard.validation;

import com.invoiceguard.invoice.InvoiceEntity;
import com.invoiceguard.invoice.InvoiceLineItemEntity;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Deterministic BigDecimal financial and completeness validation engine.
 * Independent of AI extraction: never relies on LLM math.
 */
@Component
public class FinancialValidationEngine {

    private static final BigDecimal LINE_TOLERANCE = new BigDecimal("0.02");
    private static final BigDecimal TOTAL_TOLERANCE = new BigDecimal("0.05");
    private static final Set<String> SUPPORTED_CURRENCIES = Set.of(
            "CAD", "USD", "EUR", "GBP", "AUD", "NZD", "INR", "SGD", "CHF", "JPY"
    );

    public ValidationSummary validate(InvoiceEntity invoice) {
        List<ValidationRuleResult> results = new ArrayList<>();

        validateVendor(invoice, results);
        validateInvoiceNumber(invoice, results);
        validateDates(invoice, results);
        validateCurrency(invoice, results);
        validateLineItemsAndSubtotal(invoice, results);
        validateGrandTotalEquation(invoice, results);
        validateMonetaryIntegrity(invoice, results);
        validateCompleteness(invoice, results);

        int passed = 0;
        int warnings = 0;
        int failed = 0;
        for (ValidationRuleResult r : results) {
            switch (r.status()) {
                case PASS -> passed++;
                case WARNING -> warnings++;
                case FAIL -> failed++;
            }
        }
        return new ValidationSummary(results, passed, warnings, failed);
    }

    private void validateVendor(InvoiceEntity inv, List<ValidationRuleResult> results) {
        if (isBlank(inv.getVendorName())) {
            results.add(new ValidationRuleResult(
                    "VND-001",
                    ValidationRuleStatus.FAIL,
                    "Required vendor name is missing or unreadable.",
                    "Non-empty supplier name",
                    "Missing",
                    "Inspect the original invoice and enter the legal supplier name before verification."
            ));
        } else {
            results.add(new ValidationRuleResult(
                    "VND-001",
                    ValidationRuleStatus.PASS,
                    "Vendor name extracted.",
                    "Non-empty supplier name",
                    inv.getVendorName(),
                    "No action required."
            ));
        }

        if (isBlank(inv.getVendorTaxId())) {
            results.add(new ValidationRuleResult(
                    "VND-002",
                    ValidationRuleStatus.WARNING,
                    "Vendor Tax/GST/VAT identifier was not found on the document.",
                    "Tax/GST registration number",
                    "Missing",
                    "Confirm supplier tax registration against municipal vendor master records if required."
            ));
        } else {
            results.add(new ValidationRuleResult(
                    "VND-002",
                    ValidationRuleStatus.PASS,
                    "Vendor Tax/GST identifier captured.",
                    "Present",
                    inv.getVendorTaxId(),
                    "No action required."
            ));
        }
    }

    private void validateInvoiceNumber(InvoiceEntity inv, List<ValidationRuleResult> results) {
        if (isBlank(inv.getInvoiceNumber())) {
            results.add(new ValidationRuleResult(
                    "INV-001",
                    ValidationRuleStatus.FAIL,
                    "Required invoice number is missing or unreadable.",
                    "Non-empty invoice reference",
                    "Missing",
                    "Enter the exact printed invoice number to enable duplicate prevention."
            ));
        } else {
            results.add(new ValidationRuleResult(
                    "INV-001",
                    ValidationRuleStatus.PASS,
                    "Invoice number extracted verbatim.",
                    "Non-empty invoice reference",
                    inv.getInvoiceNumber(),
                    "No action required."
            ));
        }
    }

    private void validateDates(InvoiceEntity inv, List<ValidationRuleResult> results) {
        LocalDate invDate = inv.getInvoiceDate();
        LocalDate dueDate = inv.getDueDate();

        if (invDate == null) {
            results.add(new ValidationRuleResult(
                    "DAT-001",
                    ValidationRuleStatus.FAIL,
                    "Invoice issue date is missing or could not be parsed.",
                    "Valid ISO date (YYYY-MM-DD)",
                    "Missing",
                    "Enter the printed invoice issue date from the source document."
            ));
        } else if (invDate.isAfter(LocalDate.now().plusDays(30))) {
            results.add(new ValidationRuleResult(
                    "DAT-001",
                    ValidationRuleStatus.WARNING,
                    "Invoice date is more than 30 days in the future.",
                    "Date on or near current billing cycle",
                    invDate.toString(),
                    "Verify whether the year or month was misread on a poor-quality scan."
            ));
        } else {
            results.add(new ValidationRuleResult(
                    "DAT-001",
                    ValidationRuleStatus.PASS,
                    "Invoice issue date is present and valid.",
                    "Valid date",
                    invDate.toString(),
                    "No action required."
            ));
        }

        if (dueDate == null) {
            results.add(new ValidationRuleResult(
                    "DAT-002",
                    ValidationRuleStatus.WARNING,
                    "Payment due date is not stated on the invoice.",
                    "Due date >= invoice date",
                    "Not provided",
                    "Confirm standard net payment terms (e.g., Net 30) with the supplier contract."
            ));
        } else if (invDate != null && dueDate.isBefore(invDate)) {
            results.add(new ValidationRuleResult(
                    "DAT-002",
                    ValidationRuleStatus.FAIL,
                    "Due date precedes the invoice issue date.",
                    ">= " + invDate,
                    dueDate.toString(),
                    "Correct the invoice date or due date after inspecting the original document."
            ));
        } else {
            results.add(new ValidationRuleResult(
                    "DAT-002",
                    ValidationRuleStatus.PASS,
                    "Due date is consistent with the invoice issue date.",
                    invDate != null ? ">= " + invDate : "Valid date",
                    dueDate.toString(),
                    "No action required."
            ));
        }
    }

    private void validateCurrency(InvoiceEntity inv, List<ValidationRuleResult> results) {
        String cur = inv.getCurrency();
        if (isBlank(cur)) {
            results.add(new ValidationRuleResult(
                    "CUR-001",
                    ValidationRuleStatus.WARNING,
                    "Currency code was not explicitly identified on the invoice.",
                    "ISO 4217 code (e.g., CAD, USD)",
                    "Missing",
                    "Confirm the billing currency before forwarding to accounts payable."
            ));
        } else if (!SUPPORTED_CURRENCIES.contains(cur.trim().toUpperCase())) {
            results.add(new ValidationRuleResult(
                    "CUR-001",
                    ValidationRuleStatus.WARNING,
                    "Currency code is outside the standard municipal supported currency list.",
                    String.join(", ", SUPPORTED_CURRENCIES),
                    cur,
                    "Verify foreign-currency handling and exchange policy."
            ));
        } else {
            results.add(new ValidationRuleResult(
                    "CUR-001",
                    ValidationRuleStatus.PASS,
                    "Currency code is valid and supported.",
                    "Supported ISO 4217 currency",
                    cur.trim().toUpperCase(),
                    "No action required."
            ));
        }
    }

    private void validateLineItemsAndSubtotal(InvoiceEntity inv, List<ValidationRuleResult> results) {
        List<InvoiceLineItemEntity> items = inv.getLineItems();
        if (items == null || items.isEmpty()) {
            results.add(new ValidationRuleResult(
                    "FIN-001",
                    ValidationRuleStatus.WARNING,
                    "No structured line items were extracted to cross-check arithmetic.",
                    ">= 1 line item",
                    "0 line items",
                    "Review the original invoice and add line items manually if itemized verification is required."
            ));
            return;
        }

        List<String> mismatchedLines = new ArrayList<>();
        List<String> incompleteLines = new ArrayList<>();
        BigDecimal sumLineTotals = BigDecimal.ZERO;
        boolean allLinesHaveTotal = true;

        for (int i = 0; i < items.size(); i++) {
            InvoiceLineItemEntity item = items.get(i);
            int lineNum = i + 1;
            BigDecimal qty = item.getQuantity();
            BigDecimal unit = item.getUnitPrice();
            BigDecimal total = item.getLineTotal();

            if (total != null) {
                sumLineTotals = sumLineTotals.add(total);
            } else {
                allLinesHaveTotal = false;
            }

            if (qty != null && unit != null && total != null) {
                BigDecimal expectedLine = qty.multiply(unit).setScale(2, RoundingMode.HALF_UP);
                BigDecimal actualLine = total.setScale(2, RoundingMode.HALF_UP);
                if (expectedLine.subtract(actualLine).abs().compareTo(LINE_TOLERANCE) > 0) {
                    mismatchedLines.add("Line " + lineNum + " (" + qty + " x " + unit + " = " + expectedLine + ", extracted " + actualLine + ")");
                }
            } else if (total == null || (qty == null && unit == null)) {
                incompleteLines.add("Line " + lineNum);
            }
        }

        if (!mismatchedLines.isEmpty()) {
            results.add(new ValidationRuleResult(
                    "FIN-001",
                    ValidationRuleStatus.FAIL,
                    "One or more line items fail Qty × Unit Price = Line Total: " + String.join("; ", mismatchedLines),
                    "Qty × Unit Price within ±0.02",
                    "Mismatch on " + mismatchedLines.size() + " line(s)",
                    "Verify quantity, unit price, or discount/surcharge on the flagged line items."
            ));
        } else if (!incompleteLines.isEmpty()) {
            results.add(new ValidationRuleResult(
                    "FIN-001",
                    ValidationRuleStatus.WARNING,
                    "Some line items are missing quantity, unit price, or line total (" + String.join(", ", incompleteLines) + ").",
                    "Complete qty, unit price, and line total",
                    "Partial line data",
                    "Inspect the invoice document to confirm unitemized charges or flat-rate fees."
            ));
        } else {
            results.add(new ValidationRuleResult(
                    "FIN-001",
                    ValidationRuleStatus.PASS,
                    "All " + items.size() + " line item(s) match Qty × Unit Price within rounding tolerance.",
                    "Within ±0.02 per line",
                    items.size() + " verified line(s)",
                    "No action required."
            ));
        }

        if (allLinesHaveTotal && inv.getSubtotal() != null) {
            BigDecimal expectedSubtotal = sumLineTotals.setScale(2, RoundingMode.HALF_UP);
            BigDecimal actualSubtotal = inv.getSubtotal().setScale(2, RoundingMode.HALF_UP);
            BigDecimal tolerance = TOTAL_TOLERANCE.max(LINE_TOLERANCE.multiply(BigDecimal.valueOf(items.size())));
            BigDecimal diff = expectedSubtotal.subtract(actualSubtotal).abs();

            if (diff.compareTo(tolerance) > 0) {
                // Check if line totals include tax and match grandTotal instead
                if (inv.getGrandTotal() != null && expectedSubtotal.subtract(inv.getGrandTotal().setScale(2, RoundingMode.HALF_UP)).abs().compareTo(tolerance) <= 0) {
                    results.add(new ValidationRuleResult(
                            "FIN-002",
                            ValidationRuleStatus.WARNING,
                            "Sum of line totals matches Grand Total rather than Subtotal (possible tax-inclusive line pricing).",
                            formatMoney(actualSubtotal),
                            formatMoney(expectedSubtotal),
                            "Confirm whether line items are tax-inclusive before verifying."
                    ));
                } else {
                    results.add(new ValidationRuleResult(
                            "FIN-002",
                            ValidationRuleStatus.FAIL,
                            "Sum of line-item totals does not match extracted Subtotal.",
                            formatMoney(expectedSubtotal),
                            formatMoney(actualSubtotal),
                            "Check for missed line items, misread unit prices, or OCR digit errors."
                    ));
                }
            } else {
                results.add(new ValidationRuleResult(
                        "FIN-002",
                        ValidationRuleStatus.PASS,
                        "Sum of line items reconciles with extracted Subtotal.",
                        formatMoney(expectedSubtotal),
                        formatMoney(actualSubtotal),
                        "No action required."
                ));
            }
        } else if (inv.getSubtotal() == null) {
            results.add(new ValidationRuleResult(
                    "FIN-002",
                    ValidationRuleStatus.WARNING,
                    "Subtotal was not explicitly printed or extracted; line-sum reconciliation skipped.",
                    "Explicit subtotal",
                    "Missing",
                    "Verify whether the invoice omits a subtotal row and confirm grand total directly."
            ));
        }
    }

    private void validateGrandTotalEquation(InvoiceEntity inv, List<ValidationRuleResult> results) {
        BigDecimal grand = inv.getGrandTotal();
        if (grand == null) {
            results.add(new ValidationRuleResult(
                    "FIN-003",
                    ValidationRuleStatus.FAIL,
                    "Grand total is missing or unreadable.",
                    "Valid grand total amount",
                    "Missing",
                    "Inspect the invoice and enter the payable grand total."
            ));
            return;
        }

        BigDecimal sub = inv.getSubtotal();
        if (sub == null) {
            // Try comparing sum of lines + tax - discount if subtotal absent
            results.add(new ValidationRuleResult(
                    "FIN-003",
                    ValidationRuleStatus.WARNING,
                    "Subtotal is missing, so Subtotal + Tax - Discount = Grand Total cannot be verified automatically.",
                    "Subtotal + Tax - Discount = " + formatMoney(grand),
                    "Subtotal missing",
                    "Confirm tax and grand total manually against the invoice document."
            ));
            return;
        }

        BigDecimal tax = inv.getTaxAmount() != null ? inv.getTaxAmount() : BigDecimal.ZERO;
        BigDecimal discount = inv.getDiscountAmount() != null ? inv.getDiscountAmount() : BigDecimal.ZERO;

        BigDecimal expectedGrand = sub.add(tax).subtract(discount).setScale(2, RoundingMode.HALF_UP);
        BigDecimal actualGrand = grand.setScale(2, RoundingMode.HALF_UP);
        BigDecimal diff = expectedGrand.subtract(actualGrand).abs();

        if (diff.compareTo(TOTAL_TOLERANCE) > 0) {
            // Tax-inclusive structure heuristic: subtotal == grandTotal and tax is informational
            if (inv.getTaxAmount() != null && sub.setScale(2, RoundingMode.HALF_UP).subtract(actualGrand).abs().compareTo(TOTAL_TOLERANCE) <= 0) {
                results.add(new ValidationRuleResult(
                        "FIN-003",
                        ValidationRuleStatus.WARNING,
                        "Printed Subtotal equals Grand Total while Tax (" + formatMoney(tax) + ") is also listed; invoice may use tax-inclusive pricing.",
                        formatMoney(expectedGrand),
                        formatMoney(actualGrand),
                        "Verify whether tax is already included in the subtotal before approval."
                ));
            } else {
                results.add(new ValidationRuleResult(
                        "FIN-003",
                        ValidationRuleStatus.FAIL,
                        "Calculated total (Subtotal + Tax - Discount) does not match printed Grand Total.",
                        formatMoney(expectedGrand),
                        formatMoney(actualGrand),
                        "Do not verify until discrepancy (" + formatMoney(actualGrand.subtract(expectedGrand)) + ") is resolved with supplier or corrected."
                ));
            }
        } else {
            results.add(new ValidationRuleResult(
                    "FIN-003",
                    ValidationRuleStatus.PASS,
                    "Subtotal + Tax - Discount reconciles with Grand Total.",
                    formatMoney(expectedGrand),
                    formatMoney(actualGrand),
                    "No action required."
            ));
        }
    }

    private void validateMonetaryIntegrity(InvoiceEntity inv, List<ValidationRuleResult> results) {
        List<String> negativeFields = new ArrayList<>();
        if (isNegative(inv.getSubtotal())) negativeFields.add("subtotal");
        if (isNegative(inv.getTaxAmount())) negativeFields.add("taxAmount");
        if (isNegative(inv.getDiscountAmount())) negativeFields.add("discountAmount");
        if (isNegative(inv.getGrandTotal())) negativeFields.add("grandTotal");
        if (inv.getLineItems() != null) {
            for (int i = 0; i < inv.getLineItems().size(); i++) {
                InvoiceLineItemEntity item = inv.getLineItems().get(i);
                if (isNegative(item.getQuantity())) negativeFields.add("line " + (i + 1) + " quantity");
                if (isNegative(item.getUnitPrice())) negativeFields.add("line " + (i + 1) + " unitPrice");
            }
        }

        if (!negativeFields.isEmpty()) {
            results.add(new ValidationRuleResult(
                    "FIN-004",
                    ValidationRuleStatus.WARNING,
                    "Negative monetary/quantity values detected (" + String.join(", ", negativeFields) + "); document may be a credit note or adjustment.",
                    "Non-negative standard invoice amounts",
                    "Negative value(s) present",
                    "Confirm whether this is a supplier credit note or an extraction sign error."
            ));
        } else if (inv.getGrandTotal() != null && inv.getGrandTotal().compareTo(BigDecimal.ZERO) == 0) {
            results.add(new ValidationRuleResult(
                    "FIN-004",
                    ValidationRuleStatus.WARNING,
                    "Grand total is zero ($0.00).",
                    "> 0.00",
                    "0.00",
                    "Confirm whether a zero-dollar invoice requires processing."
            ));
        } else if (inv.getGrandTotal() != null) {
            results.add(new ValidationRuleResult(
                    "FIN-004",
                    ValidationRuleStatus.PASS,
                    "All extracted monetary fields are non-negative and positive total is present.",
                    "> 0.00",
                    formatMoney(inv.getGrandTotal()),
                    "No action required."
            ));
        }
    }

    private void validateCompleteness(InvoiceEntity inv, List<ValidationRuleResult> results) {
        if (!isBlank(inv.getExtractionNotes())) {
            results.add(new ValidationRuleResult(
                    "EXT-001",
                    ValidationRuleStatus.WARNING,
                    "AI extraction flagged readability or completeness notes: " + inv.getExtractionNotes(),
                    "Clean unobstructed extraction",
                    "Notes present",
                    "Manually cross-check uncertain or low-readability fields against the original document."
            ));
        } else {
            results.add(new ValidationRuleResult(
                    "EXT-001",
                    ValidationRuleStatus.PASS,
                    "No extraction readability warnings reported.",
                    "No readability warnings",
                    "Clean",
                    "No action required."
            ));
        }
    }

    private boolean isBlank(String val) {
        return val == null || val.trim().isEmpty();
    }

    private boolean isNegative(BigDecimal val) {
        return val != null && val.compareTo(BigDecimal.ZERO) < 0;
    }

    private String formatMoney(BigDecimal val) {
        if (val == null) return "null";
        return val.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }
}
