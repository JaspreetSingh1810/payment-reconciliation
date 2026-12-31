package com.portfolio.payments.webhook;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class WebhookConfig {

    public static final String PSP_NOTIFICATIONS = "psp-notifications";

    /** This service owns the topic. Keyed by merchant reference, so one order's events stay in order. */
    @Bean
    NewTopic pspNotifications() {
        return TopicBuilder.name(PSP_NOTIFICATIONS).partitions(3).replicas(1).build();
    }
}
