package com.portfolio.payments.reconciliation;

import java.util.TimeZone;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class ReconciliationApplication {
    public static void main(String[] args) {
        // Servers run in UTC. It also avoids Windows zone names such as "Asia/Calcutta",
        // which PostgreSQL rejects when the JDBC driver sends the JVM time zone.
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        SpringApplication.run(ReconciliationApplication.class, args);
    }
}
