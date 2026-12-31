package com.portfolio.payments.reconciliation.events;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class Topics {
    public static final String PSP_NOTIFICATIONS = "psp-notifications";   // owned by webhook-service
    public static final String RECON_EXCEPTIONS = "recon-exceptions";     // owned by this service

    public record ExceptionMessage(long exceptionId) {}

    @Bean NewTopic reconExceptions() { return TopicBuilder.name(RECON_EXCEPTIONS).partitions(3).replicas(1).build(); }

    /** Declared here too (same settings) so this service also starts first on an empty broker. */
    @Bean NewTopic pspNotifications() { return TopicBuilder.name(PSP_NOTIFICATIONS).partitions(3).replicas(1).build(); }
}
