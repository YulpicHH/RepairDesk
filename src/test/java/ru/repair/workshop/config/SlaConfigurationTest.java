package ru.repair.workshop.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;

class SlaConfigurationTest {
    private final ApplicationContextRunner context = new ApplicationContextRunner()
            .withUserConfiguration(SlaConfiguration.class);

    @Test
    void rejectsEqualDurationsAtStartup() {
        assertInvalid("repair.sla.urgent must be shorter than repair.sla.normal.",
                "repair.sla.normal=48h", "repair.sla.urgent=48h");
    }

    @Test
    void rejectsZeroDurationAtStartup() {
        assertInvalid("repair.sla.urgent must be a positive duration.",
                "repair.sla.normal=48h", "repair.sla.urgent=0h");
    }

    @Test
    void rejectsNegativeDurationAtStartup() {
        assertInvalid("repair.sla.normal must be a positive duration.",
                "repair.sla.normal=-48h", "repair.sla.urgent=8h");
    }

    @Test
    void rejectsMissingDurationAtStartup() {
        assertInvalid("repair.sla.urgent must be a positive duration.", "repair.sla.normal=48h");
    }

    private void assertInvalid(String message, String... properties) {
        context.withPropertyValues(properties).run(application -> {
            assertThat(application).hasFailed();
            assertThat(application.getStartupFailure())
                    .hasRootCauseInstanceOf(IllegalArgumentException.class)
                    .hasStackTraceContaining(message);
        });
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(SlaProperties.class)
    static class SlaConfiguration {
    }
}
