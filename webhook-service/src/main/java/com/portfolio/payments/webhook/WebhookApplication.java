package com.portfolio.payments.webhook;

import java.util.TimeZone;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class WebhookApplication {
    public static void main(String[] args) {
        // Servers run in UTC. It also avoids Windows zone names such as "Asia/Calcutta",
        // which PostgreSQL rejects when the JDBC driver sends the JVM time zone.
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        SpringApplication.run(WebhookApplication.class, args);
    }
}
