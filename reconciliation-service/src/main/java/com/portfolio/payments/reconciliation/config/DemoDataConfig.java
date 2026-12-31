package com.portfolio.payments.reconciliation.config;

import org.springframework.boot.autoconfigure.flyway.FlywayMigrationStrategy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/**
 * The demo scenario uses times relative to now(), so it has to be reloaded on every start.
 * Only in the "demo" profile: wipe the schema, then run the migrations and the seed again.
 */
@Configuration
@Profile("demo")
public class DemoDataConfig {

    @Bean
    FlywayMigrationStrategy cleanThenMigrate() {
        return flyway -> {
            flyway.clean();
            flyway.migrate();
        };
    }
}
