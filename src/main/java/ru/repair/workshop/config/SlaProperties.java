package ru.repair.workshop.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties("repair.sla")
public record SlaProperties(Duration normal, Duration urgent) {
    public SlaProperties {
        requirePositive(normal, "normal");
        requirePositive(urgent, "urgent");
        if (urgent.compareTo(normal) >= 0) {
            throw new IllegalArgumentException("repair.sla.urgent must be shorter than repair.sla.normal.");
        }
    }

    private static void requirePositive(Duration value, String property) {
        if (value == null || value.isZero() || value.isNegative()) {
            throw new IllegalArgumentException("repair.sla." + property + " must be a positive duration.");
        }
    }
}
