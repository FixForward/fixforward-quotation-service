package com.fixforward.quotation.repo;
import com.fixforward.quotation.domain.*; import org.springframework.data.jpa.repository.JpaRepository; import java.util.*;
public interface QuotationRepository extends JpaRepository<Quotation,UUID>{List<Quotation> findByRepairRequestId(UUID id); List<Quotation> findByCustomerId(UUID id);}
