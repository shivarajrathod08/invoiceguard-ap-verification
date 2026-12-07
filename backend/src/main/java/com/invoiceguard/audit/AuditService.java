package com.invoiceguard.audit;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.invoiceguard.invoice.InvoiceEntity;
import com.invoiceguard.invoice.InvoiceRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class AuditService {

    private static final Logger log = LoggerFactory.getLogger(AuditService.class);

    private final AuditEventRepository auditEventRepository;
    private final InvoiceRepository invoiceRepository;
    private final ObjectMapper objectMapper;

    public AuditService(AuditEventRepository auditEventRepository,
                        InvoiceRepository invoiceRepository,
                        ObjectMapper objectMapper) {
        this.auditEventRepository = auditEventRepository;
        this.invoiceRepository = invoiceRepository;
        this.objectMapper = objectMapper;
    }

    public record AuditEventDto(
            UUID id,
            UUID invoiceId,
            String invoiceNumber,
            String vendorName,
            String originalFilename,
            AuditEventType eventType,
            ActorType actorType,
            String actorName,
            String summary,
            JsonNode details,
            Instant createdAt
    ) {}

    @Transactional
    public AuditEventEntity recordEvent(UUID invoiceId,
                                        AuditEventType eventType,
                                        ActorType actorType,
                                        String actorName,
                                        String summary,
                                        Object details) {
        AuditEventEntity entity = new AuditEventEntity();
        entity.setInvoiceId(invoiceId);
        entity.setEventType(eventType);
        entity.setActorType(actorType);
        entity.setActorName((actorName == null || actorName.isBlank()) ? "System" : actorName.trim());
        entity.setSummary(summary);
        if (details != null) {
            try {
                entity.setDetailsJson(objectMapper.writeValueAsString(details));
            } catch (JsonProcessingException e) {
                log.warn("Failed to serialize audit details for invoice {}: {}", invoiceId, e.getMessage());
            }
        }
        return auditEventRepository.save(entity);
    }

    @Transactional(readOnly = true)
    public List<AuditEventDto> getInvoiceAuditTrail(UUID invoiceId) {
        InvoiceEntity inv = invoiceRepository.findById(invoiceId).orElse(null);
        List<AuditEventEntity> events = auditEventRepository.findByInvoiceIdOrderByCreatedAtDesc(invoiceId);
        return events.stream()
                .map(ev -> toDto(ev, inv))
                .toList();
    }

    @Transactional(readOnly = true)
    public Page<AuditEventDto> searchAuditTrail(AuditEventType eventType,
                                                ActorType actorType,
                                                String search,
                                                int page,
                                                int size) {
        PageRequest pageable = PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)));
        String q = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);

        Page<AuditEventEntity> rawPage;
        if (q.isEmpty()) {
            rawPage = auditEventRepository.findFiltered(eventType, actorType, pageable);
        } else {
            List<UUID> matchingInvoiceIds = invoiceRepository.findAll().stream()
                    .filter(inv -> containsIgnoreCase(inv.getVendorName(), q)
                            || containsIgnoreCase(inv.getInvoiceNumber(), q)
                            || containsIgnoreCase(inv.getOriginalFilename(), q))
                    .map(InvoiceEntity::getId)
                    .toList();
            if (matchingInvoiceIds.isEmpty()) {
                return new PageImpl<>(List.of(), pageable, 0);
            }
            rawPage = auditEventRepository.searchAuditEvents(eventType, actorType, matchingInvoiceIds, pageable);
        }

        Set<UUID> invoiceIds = rawPage.getContent().stream()
                .map(AuditEventEntity::getInvoiceId)
                .collect(Collectors.toSet());
        Map<UUID, InvoiceEntity> invoiceMap = invoiceRepository.findAllById(invoiceIds).stream()
                .collect(Collectors.toMap(InvoiceEntity::getId, i -> i));

        List<AuditEventDto> dtos = rawPage.getContent().stream()
                .map(ev -> toDto(ev, invoiceMap.get(ev.getInvoiceId())))
                .toList();
        return new PageImpl<>(dtos, pageable, rawPage.getTotalElements());
    }

    private AuditEventDto toDto(AuditEventEntity ev, InvoiceEntity inv) {
        JsonNode detailsNode = null;
        if (ev.getDetailsJson() != null && !ev.getDetailsJson().isBlank()) {
            try {
                detailsNode = objectMapper.readTree(ev.getDetailsJson());
            } catch (JsonProcessingException ignored) {
                detailsNode = null;
            }
        }
        return new AuditEventDto(
                ev.getId(),
                ev.getInvoiceId(),
                inv != null ? inv.getInvoiceNumber() : null,
                inv != null ? inv.getVendorName() : null,
                inv != null ? inv.getOriginalFilename() : null,
                ev.getEventType(),
                ev.getActorType(),
                ev.getActorName(),
                ev.getSummary(),
                detailsNode,
                ev.getCreatedAt()
        );
    }

    private boolean containsIgnoreCase(String value, String queryLower) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(queryLower);
    }
}
