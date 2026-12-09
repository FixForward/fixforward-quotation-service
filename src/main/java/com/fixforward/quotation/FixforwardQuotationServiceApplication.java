package com.fixforward.quotation;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class FixforwardQuotationServiceApplication {
  public static void main(String[] args) { SpringApplication.run(FixforwardQuotationServiceApplication.class, args); }
}
