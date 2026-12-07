package com.invoiceguard.validation;

import java.util.List;

public record ValidationSummary(
        List<ValidationRuleResult> results,
        int passedCount,
        int warningCount,
        int failCount
) {
    public boolean hasIssues() {
        return warningCount > 0 || failCount > 0;
    }
}
