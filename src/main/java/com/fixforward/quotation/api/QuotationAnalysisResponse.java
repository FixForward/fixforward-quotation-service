package com.fixforward.quotation.api;

import java.util.List;

/** Advisory output returned by AI Service. */
public record QuotationAnalysisResponse(
        String summary,
        String priceAssessment,
        String valueAssessment,
        List<String> risks,
        List<String> questionsForProvider,
        String recommendation,
        String disclaimer) {}
