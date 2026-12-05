package com.fixforward.quotation.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

@Entity @Table(name="quotations")
public class Quotation {
  @Id private UUID id;
  @Column(nullable=false) private UUID repairRequestId;
  @Column(nullable=false) private UUID providerId;
  @Column(nullable=false) private UUID customerId;
  @Enumerated(EnumType.STRING) @Column(nullable=false) private QuotationStatus status;
  @Column(nullable=false,length=3) private String currency;
  @Column(nullable=false,precision=12,scale=2) private BigDecimal subtotal;
  @Column(nullable=false,precision=12,scale=2) private BigDecimal tax;
  @Column(nullable=false,precision=12,scale=2) private BigDecimal total;
  @Column(columnDefinition="text") private String aiAnalysis;
  @Column(nullable=false) private Instant createdAt;
  @Column(nullable=false) private Instant updatedAt;
  @OneToMany(mappedBy="quotation",cascade=CascadeType.ALL,orphanRemoval=true,fetch=FetchType.EAGER)
  private List<QuotationItem> items = new ArrayList<>();
  protected Quotation() {}
  public Quotation(UUID repairRequestId,UUID providerId,UUID customerId,String currency){this.id=UUID.randomUUID();this.repairRequestId=repairRequestId;this.providerId=providerId;this.customerId=customerId;this.currency=currency;this.status=QuotationStatus.SUBMITTED;this.createdAt=Instant.now();this.updatedAt=createdAt;}
  public void addItem(QuotationItem item){items.add(item);item.setQuotation(this);}
  public UUID getId(){return id;} public UUID getRepairRequestId(){return repairRequestId;} public UUID getProviderId(){return providerId;} public UUID getCustomerId(){return customerId;} public QuotationStatus getStatus(){return status;} public void setStatus(QuotationStatus s){status=s;touch();} public String getCurrency(){return currency;} public BigDecimal getSubtotal(){return subtotal;} public void setSubtotal(BigDecimal v){subtotal=v;} public BigDecimal getTax(){return tax;} public void setTax(BigDecimal v){tax=v;} public BigDecimal getTotal(){return total;} public void setTotal(BigDecimal v){total=v;} public String getAiAnalysis(){return aiAnalysis;} public void setAiAnalysis(String v){aiAnalysis=v;touch();} public Instant getCreatedAt(){return createdAt;} public Instant getUpdatedAt(){return updatedAt;} public List<QuotationItem> getItems(){return items;} private void touch(){updatedAt=Instant.now();}
}
