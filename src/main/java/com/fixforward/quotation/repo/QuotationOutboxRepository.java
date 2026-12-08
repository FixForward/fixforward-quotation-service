package com.fixforward.quotation.repo;

import com.fixforward.quotation.domain.QuotationOutboxEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface QuotationOutboxRepository extends JpaRepository<QuotationOutboxEvent, UUID> {
    List<QuotationOutboxEvent> findTop100ByPublishedAtIsNullOrderByOccurredAtAsc();
    long countByAggregateId(UUID aggregateId);
}