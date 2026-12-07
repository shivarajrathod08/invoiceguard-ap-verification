package com.invoiceguard.validation;

import com.invoiceguard.invoice.InvoiceEntity;
import com.invoiceguard.invoice.InvoiceLineItemEntity;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class FinancialValidationEngineTest {

    private final FinancialValidationEngine engine = new FinancialValidationEngine();

    @Test
    void cleanInvoicePassesAllRules() {
        InvoiceEntity inv = baseCleanInvoice();
        ValidationSummary summary = engine.validate(inv);

        assertThat(summary.failCount()).isZero();
        assertThat(summary.warningCount()).isZero();
        assertThat(summary.passedCount()).isGreaterThanOrEqualTo(7);
        assertThat(summary.hasIssues()).isFalse();
    }

    @Test
    void mismatchedGrandTotalFailsFin003() {
        InvoiceEntity inv = baseCleanInvoice();
        inv.setGrandTotal(new BigDecimal("1999.00"));

        ValidationSummary summary = engine.validate(inv);

        assertThat(summary.failCount()).isEqualTo(1);
        assertThat(summary.results())
                .anySatisfy(r -> {
                    assertThat(r.ruleId()).isEqualTo("FIN-003");
                    assertThat(r.status()).isEqualTo(ValidationRuleStatus.FAIL);
                });
    }

    @Test
    void mismatchedLineItemArithmeticFailsFin001() {
        InvoiceEntity inv = baseCleanInvoice();
        inv.getLineItems().get(0).setLineTotal(new BigDecimal("500.00"));

        ValidationSummary summary = engine.validate(inv);

        assertThat(summary.results())
                .anySatisfy(r -> {
                    assertThat(r.ruleId()).isEqualTo("FIN-001");
                    assertThat(r.status()).isEqualTo(ValidationRuleStatus.FAIL);
                });
    }

    @Test
    void taxInclusiveStructureProducesWarningNotFalseFailure() {
        InvoiceEntity inv = baseCleanInvoice();
        inv.setSubtotal(new BigDecimal("1100.00"));
        inv.setTaxAmount(new BigDecimal("100.00"));
        inv.setGrandTotal(new BigDecimal("1100.00"));

        ValidationSummary summary = engine.validate(inv);

        assertThat(summary.results())
                .anySatisfy(r -> {
                    assertThat(r.ruleId()).isEqualTo("FIN-003");
                    assertThat(r.status()).isEqualTo(ValidationRuleStatus.WARNING);
                    assertThat(r.explanation()).contains("tax-inclusive");
                });
    }

    @Test
    void missingRequiredFieldsFailValidation() {
        InvoiceEntity inv = new InvoiceEntity();
        inv.setExtractionNotes("Blurry scan, vendor header obscured.");

        ValidationSummary summary = engine.validate(inv);

        assertThat(summary.failCount()).isGreaterThanOrEqualTo(4);
        assertThat(summary.results())
                .filteredOn(r -> r.status() == ValidationRuleStatus.FAIL)
                .extracting(ValidationRuleResult::ruleId)
                .contains("VND-001", "INV-001", "DAT-001", "FIN-003");
        assertThat(summary.results())
                .anySatisfy(r -> {
                    assertThat(r.ruleId()).isEqualTo("EXT-001");
                    assertThat(r.status()).isEqualTo(ValidationRuleStatus.WARNING);
                });
    }

    @Test
    void dueDateBeforeInvoiceDateFailsDat002() {
        InvoiceEntity inv = baseCleanInvoice();
        inv.setInvoiceDate(LocalDate.of(2026, 3, 20));
        inv.setDueDate(LocalDate.of(2026, 3, 10));

        ValidationSummary summary = engine.validate(inv);

        assertThat(summary.results())
                .anySatisfy(r -> {
                    assertThat(r.ruleId()).isEqualTo("DAT-002");
                    assertThat(r.status()).isEqualTo(ValidationRuleStatus.FAIL);
                });
    }

    @Test
    void roundingWithinTwoCentsPasses() {
        InvoiceEntity inv = baseCleanInvoice();
        inv.getLineItems().get(0).setQuantity(new BigDecimal("3"));
        inv.getLineItems().get(0).setUnitPrice(new BigDecimal("33.33"));
        inv.getLineItems().get(0).setLineTotal(new BigDecimal("100.00")); // 99.99 vs 100.00 = 0.01 diff
        inv.setSubtotal(new BigDecimal("100.00"));
        inv.setTaxAmount(new BigDecimal("10.00"));
        inv.setGrandTotal(new BigDecimal("110.00"));

        ValidationSummary summary = engine.validate(inv);
        assertThat(summary.failCount()).isZero();
    }

    private InvoiceEntity baseCleanInvoice() {
        InvoiceEntity inv = new InvoiceEntity();
        inv.setVendorName("CivicTech Solutions Ltd.");
        inv.setVendorTaxId("849201442RT0001");
        inv.setInvoiceNumber("INV-2026-0042");
        inv.setInvoiceDate(LocalDate.of(2026, 3, 1));
        inv.setDueDate(LocalDate.of(2026, 3, 31));
        inv.setCurrency("CAD");
        inv.setSubtotal(new BigDecimal("1000.00"));
        inv.setTaxAmount(new BigDecimal("100.00"));
        inv.setDiscountAmount(BigDecimal.ZERO);
        inv.setGrandTotal(new BigDecimal("1100.00"));

        InvoiceLineItemEntity li = new InvoiceLineItemEntity();
        li.setDescription("Telemetry Equipment");
        li.setQuantity(new BigDecimal("10"));
        li.setUnitPrice(new BigDecimal("100.00"));
        li.setLineTotal(new BigDecimal("1000.00"));
        inv.replaceLineItems(List.of(li));
        return inv;
    }
}
