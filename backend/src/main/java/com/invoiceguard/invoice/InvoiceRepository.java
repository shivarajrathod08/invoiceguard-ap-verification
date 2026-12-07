package com.invoiceguard.invoice;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InvoiceRepository extends JpaRepository<InvoiceEntity, UUID>, JpaSpecificationExecutor<InvoiceEntity> {

    @Query(value = "SELECT pg_advisory_xact_lock(hashtext(:lockKey))", nativeQuery = true)
    void acquireAdvisoryLock(@Param("lockKey") String lockKey);

    @Query("""
            SELECT i FROM InvoiceEntity i
            WHERE i.fileSha256 = :sha256
              AND i.duplicateStatus IN ('NONE', 'POTENTIAL')
              AND i.status <> 'REJECTED'
            ORDER BY i.createdAt ASC
            """)
    List<InvoiceEntity> findCanonicalByFileSha256(@Param("sha256") String sha256);

    @Query("""
            SELECT i FROM InvoiceEntity i
            WHERE i.normalizedVendorName = :normVendor
              AND i.normalizedInvoiceNumber = :normInvoiceNum
              AND i.id <> :excludeId
            ORDER BY
              CASE WHEN i.status = 'VERIFIED' THEN 0
                   WHEN i.status <> 'REJECTED' AND i.duplicateStatus IN ('NONE', 'POTENTIAL') THEN 1
                   WHEN i.status <> 'REJECTED' THEN 2
                   ELSE 3 END ASC,
              i.createdAt ASC
            """)
    List<InvoiceEntity> findIdentityMatchesByVendorAndInvoiceNumber(
            @Param("normVendor") String normVendor,
            @Param("normInvoiceNum") String normInvoiceNum,
            @Param("excludeId") UUID excludeId);

    @Query("""
            SELECT i FROM InvoiceEntity i
            WHERE i.normalizedVendorName = :normVendor
              AND i.status <> 'REJECTED'
              AND i.id <> :excludeId
              AND i.grandTotal IS NOT NULL
              AND ABS(i.grandTotal - :amount) <= :tolerance
            ORDER BY i.createdAt DESC
            """)
    List<InvoiceEntity> findPotentialDuplicatesByVendorAndAmount(
            @Param("normVendor") String normVendor,
            @Param("amount") BigDecimal amount,
            @Param("tolerance") BigDecimal tolerance,
            @Param("excludeId") UUID excludeId);

    @Query("SELECT i.status, COUNT(i) FROM InvoiceEntity i GROUP BY i.status")
    List<Object[]> countGroupedByStatus();

    @Query("SELECT COUNT(i) FROM InvoiceEntity i WHERE i.duplicateStatus <> 'NONE'")
    long countFlaggedDuplicates();

    @Query("SELECT COUNT(i) FROM InvoiceEntity i WHERE i.validationFailCount > 0 OR i.validationWarningCount > 0")
    long countWithValidationIssues();

    @Query("""
            SELECT i FROM InvoiceEntity i
            WHERE i.status IN ('NEEDS_REVIEW', 'READY_FOR_REVIEW', 'FAILED')
              AND (i.duplicateStatus <> 'NONE' OR i.validationFailCount > 0 OR i.validationWarningCount > 0 OR i.status = 'FAILED')
            ORDER BY i.createdAt DESC
            """)
    List<InvoiceEntity> findPriorityQueue(org.springframework.data.domain.Pageable pageable);

    List<InvoiceEntity> findTop10ByOrderByCreatedAtDesc();

    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = "lineItems")
    Optional<InvoiceEntity> findById(UUID id);
}
