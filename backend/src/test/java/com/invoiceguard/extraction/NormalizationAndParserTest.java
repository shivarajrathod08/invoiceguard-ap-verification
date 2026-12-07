package com.invoiceguard.extraction;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.invoiceguard.duplicate.NormalizationUtils;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class NormalizationAndParserTest {

    private final ExtractionResultParser parser = new ExtractionResultParser(new ObjectMapper());

    @Test
    void normalizesVendorNamesAndPreservesLeadingZerosInInvoiceNumbers() {
        assertThat(NormalizationUtils.normalizeVendorName("CivicTech Solutions Ltd."))
                .isEqualTo("civictech solutions");
        assertThat(NormalizationUtils.normalizeVendorName("CIVICTECH SOLUTIONS, INC."))
                .isEqualTo("civictech solutions");
        assertThat(NormalizationUtils.normalizeVendorName("  ABC\u00A0OFFICE,  SUPPLIES  LTD. "))
                .isEqualTo("abc office supplies");
        assertThat(NormalizationUtils.normalizeVendorName("O'Brien & Sons Corp."))
                .isEqualTo("obrien sons");

        assertThat(NormalizationUtils.normalizeInvoiceNumber("INV-2026-0042"))
                .isEqualTo("INV20260042");
        assertThat(NormalizationUtils.normalizeInvoiceNumber("inv 2026/0042"))
                .isEqualTo("INV20260042");
        assertThat(NormalizationUtils.normalizeInvoiceNumber("ABC\u20132026\u20141042"))
                .isEqualTo("ABC20261042");
    }

    @Test
    void parserPreservesLeadingZerosAndNullsAndHandlesFences() throws Exception {
        String raw = """
                ```json
                {
                  "vendorName": "Northstar Fleet Services",
                  "vendorAddress": null,
                  "vendorTaxId": "N/A",
                  "invoiceNumber": "0042-A",
                  "invoiceDate": "2026-03-10",
                  "dueDate": null,
                  "currency": "usd",
                  "purchaseOrderNumber": "PO-0091",
                  "subtotal": 250.50,
                  "taxRate": 8.0,
                  "taxAmount": 20.04,
                  "discountAmount": null,
                  "grandTotal": 270.54,
                  "lineItems": [
                    {
                      "description": "Brake Pad Kit",
                      "quantity": 2,
                      "unitPrice": 125.25,
                      "lineTotal": 250.50
                    }
                  ],
                  "extractionNotes": null,
                  "evidenceSnippets": ["Invoice #0042-A"]
                }
                ```
                """;

        ExtractionResultParser.ParsedExtraction parsed = parser.parse(raw);
        assertThat(parsed.data().invoiceNumber()).isEqualTo("0042-A");
        assertThat(parsed.data().vendorTaxId()).isNull();
        assertThat(parsed.data().vendorAddress()).isNull();
        assertThat(parsed.data().currency()).isEqualTo("USD");
        assertThat(parsed.data().grandTotal()).isEqualByComparingTo(new BigDecimal("270.54"));
        assertThat(parsed.data().lineItems()).hasSize(1);
    }

    @Test
    void malformedJsonThrowsJsonProcessingException() {
        assertThatThrownBy(() -> parser.parse("{not valid json"))
                .isInstanceOf(JsonProcessingException.class);
    }
}
