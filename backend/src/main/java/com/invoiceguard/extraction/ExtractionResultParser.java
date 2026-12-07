package com.invoiceguard.extraction;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Parses and sanitizes structured JSON output from Gemini into strongly-typed DTOs.
 * Never invents missing values and handles malformed/partial JSON safely.
 */
@Component
public class ExtractionResultParser {

    private static final List<DateTimeFormatter> FALLBACK_DATE_FORMATTERS = List.of(
            DateTimeFormatter.ISO_LOCAL_DATE,
            DateTimeFormatter.ofPattern("yyyy/MM/dd"),
            DateTimeFormatter.ofPattern("MM/dd/yyyy"),
            DateTimeFormatter.ofPattern("dd/MM/yyyy"),
            DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH),
            DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.ENGLISH)
    );

    private final ObjectMapper objectMapper;

    public ExtractionResultParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public record ParsedExtraction(
            ExtractedInvoiceData data,
            String sanitizedRawJson
    ) {}

    public ParsedExtraction parse(String rawModelText) throws JsonProcessingException {
        if (rawModelText == null || rawModelText.isBlank()) {
            throw new IllegalArgumentException("Model returned empty extraction output.");
        }
        String cleanedJson = stripMarkdownCodeFences(rawModelText.trim());
        JsonNode root = objectMapper.readTree(cleanedJson);
        if (!root.isObject()) {
            throw new IllegalArgumentException("Expected JSON object from extraction model.");
        }

        List<String> parseWarnings = new ArrayList<>();
        String vendorName = textOrNull(root.get("vendorName"));
        String vendorAddress = textOrNull(root.get("vendorAddress"));
        String vendorTaxId = textOrNull(root.get("vendorTaxId"));
        String invoiceNumber = textOrNull(root.get("invoiceNumber")); // preserved verbatim
        LocalDate invoiceDate = parseDate(root.get("invoiceDate"), "invoiceDate", parseWarnings);
        LocalDate dueDate = parseDate(root.get("dueDate"), "dueDate", parseWarnings);
        String currency = normalizeCurrency(textOrNull(root.get("currency")));
        String poNumber = textOrNull(root.get("purchaseOrderNumber"));
        BigDecimal subtotal = parseDecimal(root.get("subtotal"), "subtotal", parseWarnings);
        BigDecimal taxRate = parseDecimal(root.get("taxRate"), "taxRate", parseWarnings);
        BigDecimal taxAmount = parseDecimal(root.get("taxAmount"), "taxAmount", parseWarnings);
        BigDecimal discountAmount = parseDecimal(root.get("discountAmount"), "discountAmount", parseWarnings);
        BigDecimal grandTotal = parseDecimal(root.get("grandTotal"), "grandTotal", parseWarnings);

        List<ExtractedInvoiceData.ExtractedLineItem> items = new ArrayList<>();
        JsonNode itemsNode = root.get("lineItems");
        if (itemsNode != null && itemsNode.isArray()) {
            for (JsonNode itemNode : itemsNode) {
                if (!itemNode.isObject()) continue;
                String desc = textOrNull(itemNode.get("description"));
                BigDecimal qty = parseDecimal(itemNode.get("quantity"), "lineItem.quantity", parseWarnings);
                BigDecimal unit = parseDecimal(itemNode.get("unitPrice"), "lineItem.unitPrice", parseWarnings);
                BigDecimal lineTaxRate = parseDecimal(itemNode.get("taxRate"), "lineItem.taxRate", parseWarnings);
                BigDecimal lineTaxAmount = parseDecimal(itemNode.get("taxAmount"), "lineItem.taxAmount", parseWarnings);
                BigDecimal lineTotal = parseDecimal(itemNode.get("lineTotal"), "lineItem.lineTotal", parseWarnings);
                if (desc != null || qty != null || unit != null || lineTotal != null) {
                    items.add(new ExtractedInvoiceData.ExtractedLineItem(desc, qty, unit, lineTaxRate, lineTaxAmount, lineTotal));
                }
            }
        }

        String modelNotes = textOrNull(root.get("extractionNotes"));
        String combinedNotes = combineNotes(modelNotes, parseWarnings);

        List<String> snippets = new ArrayList<>();
        JsonNode snippetsNode = root.get("evidenceSnippets");
        if (snippetsNode != null && snippetsNode.isArray()) {
            for (JsonNode s : snippetsNode) {
                String txt = textOrNull(s);
                if (txt != null) {
                    snippets.add(txt.length() > 300 ? txt.substring(0, 300) : txt);
                }
            }
        }

        ExtractedInvoiceData data = new ExtractedInvoiceData(
                vendorName,
                vendorAddress,
                vendorTaxId,
                invoiceNumber,
                invoiceDate,
                dueDate,
                currency,
                poNumber,
                subtotal,
                taxRate,
                taxAmount,
                discountAmount,
                grandTotal,
                items,
                combinedNotes,
                snippets
        );
        return new ParsedExtraction(data, objectMapper.writeValueAsString(root));
    }

    private String stripMarkdownCodeFences(String raw) {
        if (raw.startsWith("```")) {
            int firstNewline = raw.indexOf('\n');
            if (firstNewline > 0) {
                raw = raw.substring(firstNewline + 1);
            }
            if (raw.endsWith("```")) {
                raw = raw.substring(0, raw.length() - 3);
            }
        }
        return raw.trim();
    }

    private String textOrNull(JsonNode node) {
        if (node == null || node.isNull()) return null;
        String val = node.asText();
        if (val == null) return null;
        val = val.trim();
        if (val.isEmpty() || "null".equalsIgnoreCase(val) || "n/a".equalsIgnoreCase(val)) {
            return null;
        }
        return val;
    }

    private String normalizeCurrency(String raw) {
        if (raw == null) return null;
        String upper = raw.trim().toUpperCase(Locale.ROOT);
        if ("$".equals(upper)) return null; // ambiguous without country context
        if (upper.length() > 16) return upper.substring(0, 16);
        return upper;
    }

    private LocalDate parseDate(JsonNode node, String fieldName, List<String> warnings) {
        String raw = textOrNull(node);
        if (raw == null) return null;
        for (DateTimeFormatter fmt : FALLBACK_DATE_FORMATTERS) {
            try {
                return LocalDate.parse(raw, fmt);
            } catch (DateTimeParseException ignored) {
            }
        }
        warnings.add("Unparseable date for " + fieldName + ": '" + raw + "'");
        return null;
    }

    private BigDecimal parseDecimal(JsonNode node, String fieldName, List<String> warnings) {
        if (node == null || node.isNull()) return null;
        if (node.isNumber()) {
            return node.decimalValue();
        }
        String raw = textOrNull(node);
        if (raw == null) return null;
        String sanitized = raw.replaceAll("[,$\\s]", "");
        if (sanitized.isEmpty()) return null;
        try {
            return new BigDecimal(sanitized);
        } catch (NumberFormatException e) {
            warnings.add("Unparseable numeric value for " + fieldName + ": '" + raw + "'");
            return null;
        }
    }

    private String combineNotes(String modelNotes, List<String> parseWarnings) {
        if (parseWarnings.isEmpty()) return modelNotes;
        String joined = String.join("; ", parseWarnings);
        if (modelNotes == null || modelNotes.isBlank()) return joined;
        return modelNotes + " | Parser notes: " + joined;
    }
}
