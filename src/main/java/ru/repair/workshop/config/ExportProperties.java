package ru.repair.workshop.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.nio.file.Path;

@ConfigurationProperties("repair.export")
public record ExportProperties(Path directory) {
}
