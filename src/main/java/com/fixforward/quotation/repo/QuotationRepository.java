package com.fixforward.quotation.repo;

import com.fixforward.quotation.domain.Quotation;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface QuotationRepository extends JpaRepository<Quotation, UUID> {
    List<Quotation> findByRepairRequestId(UUID id);
    List<Quotation> findByCustomerId(UUID id);
    @Query("select q.repairRequestId from Quotation q where q.id = :id")
    java.util.Optional<UUID> findRepairRequestIdById(@Param("id") UUID id);

    /**
     * Serializes competing acceptance operations for the same repair request.
     * The caller must execute this query inside a transaction.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select q from Quotation q where q.repairRequestId = :repairRequestId")
    List<Quotation> findByRepairRequestIdForUpdate(@Param("repairRequestId") UUID repairRequestId);
}
