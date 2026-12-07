package com.fixforward.quotation.service;

public class QuotationAiServiceException extends RuntimeException {
    public QuotationAiServiceException(String message, Throwable cause) {
        super(message, cause);
    }

    public QuotationAiServiceException(String message) {
        super(message);
    }
}
