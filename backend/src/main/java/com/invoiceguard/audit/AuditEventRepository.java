package com.invoiceguard.audit;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface AuditEventRepository extends JpaRepository<AuditEventEntity, UUID>, JpaSpecificationExecutor<AuditEventEntity> {

    List<AuditEventEntity> findByInvoiceIdOrderByCreatedAtDesc(UUID invoiceId);

    @Query("""
            SELECT a FROM AuditEventEntity a
            WHERE (:eventType IS NULL OR a.eventType = :eventType)
              AND (:actorType IS NULL OR a.actorType = :actorType)
              AND (:invoiceIds IS NULL OR a.invoiceId IN :invoiceIds)
            ORDER BY a.createdAt DESC
            """)
    Page<AuditEventEntity> searchAuditEvents(
            @Param("eventType") AuditEventType eventType,
            @Param("actorType") ActorType actorType,
            @Param("invoiceIds") List<UUID> invoiceIds,
            Pageable pageable);

    @Query("""
            SELECT a FROM AuditEventEntity a
            WHERE (:eventType IS NULL OR a.eventType = :eventType)
              AND (:actorType IS NULL OR a.actorType = :actorType)
            ORDER BY a.createdAt DESC
            """)
    Page<AuditEventEntity> findFiltered(
            @Param("eventType") AuditEventType eventType,
            @Param("actorType") ActorType actorType,
            Pageable pageable);
}
