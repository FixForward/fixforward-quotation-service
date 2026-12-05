package com.fixforward.quotation.domain;
import jakarta.persistence.*; import java.math.*; import java.util.*;
@Entity @Table(name="quotation_items")
public class QuotationItem {
 @Id private UUID id; @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="quotation_id",nullable=false) private Quotation quotation;
 @Column(nullable=false) private String kind; @Column(nullable=false) private String description; @Column(nullable=false,precision=12,scale=3) private BigDecimal quantity; @Column(nullable=false,precision=12,scale=2) private BigDecimal unitPrice; @Column(nullable=false,precision=12,scale=2) private BigDecimal lineTotal;
 protected QuotationItem(){} public QuotationItem(String k,String d,BigDecimal q,BigDecimal p){id=UUID.randomUUID();kind=k;description=d;quantity=q;unitPrice=p;lineTotal=q.multiply(p).setScale(2,RoundingMode.HALF_UP);} public void setQuotation(Quotation q){quotation=q;} public UUID getId(){return id;} public String getKind(){return kind;} public String getDescription(){return description;} public BigDecimal getQuantity(){return quantity;} public BigDecimal getUnitPrice(){return unitPrice;} public BigDecimal getLineTotal(){return lineTotal;}
}
