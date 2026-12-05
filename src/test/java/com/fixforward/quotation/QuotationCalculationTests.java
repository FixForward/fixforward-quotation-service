package com.fixforward.quotation;

import com.fixforward.quotation.domain.QuotationItem;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import static org.assertj.core.api.Assertions.assertThat;

class QuotationCalculationTests {
  @Test void lineTotalsAndTaxAreDeterministic() {
    var parts = new QuotationItem("PART", "Pump", new BigDecimal("2"), new BigDecimal("10"));
    var labour = new QuotationItem("LABOUR", "Work", BigDecimal.ONE, new BigDecimal("20"));
    var subtotal = parts.getLineTotal().add(labour.getLineTotal());
    var tax = subtotal.multiply(new BigDecimal("0.20")).setScale(2);
    assertThat(parts.getLineTotal()).isEqualByComparingTo("20.00");
    assertThat(subtotal).isEqualByComparingTo("40.00");
    assertThat(tax).isEqualByComparingTo("8.00");
  }
}
