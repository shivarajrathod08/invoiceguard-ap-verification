package com.invoiceguard.validation;

public record ValidationRuleResult(
        String ruleId,
        ValidationRuleStatus status,
        String explanation,
        String expectedValue,
        String extractedValue,
        String recommendedAction
) {}
