package com.invoiceguard.dashboard;

import com.invoiceguard.invoice.InvoiceDtos;
import com.invoiceguard.invoice.InvoiceEntity;
import com.invoiceguard.invoice.InvoiceRepository;
import com.invoiceguard.invoice.InvoiceService;
import com.invoiceguard.invoice.InvoiceStatus;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class DashboardService {

    private final InvoiceRepository invoiceRepository;
    private final InvoiceService invoiceService;

    public DashboardService(InvoiceRepository invoiceRepository, InvoiceService invoiceService) {
        this.invoiceRepository = invoiceRepository;
        this.invoiceService = invoiceService;
    }

    public record DashboardSummaryDto(
            long totalInvoicesReceived,
            long awaitingReview,
            long flaggedDuplicates,
            long validationIssues,
            long verifiedInvoices,
            Map<String, Long> statusDistribution,
            List<InvoiceDtos.InvoiceSummaryDto> recentActivity,
            List<InvoiceDtos.InvoiceSummaryDto> priorityQueue
    ) {}

    @Transactional(readOnly = true)
    public DashboardSummaryDto getSummary() {
        Map<InvoiceStatus, Long> counts = new EnumMap<>(InvoiceStatus.class);
        for (InvoiceStatus s : InvoiceStatus.values()) {
            counts.put(s, 0L);
        }
        long total = 0;
        for (Object[] row : invoiceRepository.countGroupedByStatus()) {
            InvoiceStatus status = (InvoiceStatus) row[0];
            long count = ((Number) row[1]).longValue();
            counts.put(status, count);
            total += count;
        }

        long awaitingReview = counts.get(InvoiceStatus.READY_FOR_REVIEW) + counts.get(InvoiceStatus.NEEDS_REVIEW);
        long flaggedDuplicates = invoiceRepository.countFlaggedDuplicates();
        long validationIssues = invoiceRepository.countWithValidationIssues();
        long verifiedInvoices = counts.get(InvoiceStatus.VERIFIED);

        Map<String, Long> statusDistribution = new LinkedHashMap<>();
        for (InvoiceStatus s : InvoiceStatus.values()) {
            statusDistribution.put(s.name(), counts.get(s));
        }

        List<InvoiceDtos.InvoiceSummaryDto> recent = invoiceRepository.findTop10ByOrderByCreatedAtDesc()
                .stream()
                .map(invoiceService::toSummaryDto)
                .toList();

        List<InvoiceEntity> priorityEntities = invoiceRepository.findPriorityQueue(PageRequest.of(0, 8));
        List<InvoiceDtos.InvoiceSummaryDto> priorityQueue = priorityEntities.stream()
                .map(invoiceService::toSummaryDto)
                .toList();

        return new DashboardSummaryDto(
                total,
                awaitingReview,
                flaggedDuplicates,
                validationIssues,
                verifiedInvoices,
                statusDistribution,
                recent,
                priorityQueue
        );
    }
}
