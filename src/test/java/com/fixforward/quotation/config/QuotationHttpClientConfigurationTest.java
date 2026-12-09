package com.fixforward.quotation.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.web.client.RestClient;

class QuotationHttpClientConfigurationTest {

    @Test
    void providesIndependentRestClientBuilders() {
        try (var context = new AnnotationConfigApplicationContext(QuotationHttpClientConfiguration.class)) {
            RestClient.Builder first = context.getBean(RestClient.Builder.class);
            RestClient.Builder second = context.getBean(RestClient.Builder.class);

            assertThat(first).isNotSameAs(second);
        }
    }
}
