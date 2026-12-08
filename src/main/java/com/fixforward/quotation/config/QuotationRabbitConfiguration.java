package com.fixforward.quotation.config;

import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class QuotationRabbitConfiguration {
    @Bean
    TopicExchange fixforwardEventsExchange() {
        return new TopicExchange("fixforward.events", true, false);
    }
}
