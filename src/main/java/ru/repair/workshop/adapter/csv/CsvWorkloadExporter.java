package ru.repair.workshop.adapter.csv;

import ru.repair.workshop.application.WorkloadReport;
import ru.repair.workshop.domain.TicketStatus;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Optional;

import static java.nio.file.StandardCopyOption.ATOMIC_MOVE;
import static java.nio.file.StandardCopyOption.REPLACE_EXISTING;

public final class CsvWorkloadExporter {
    public static final String FILE_NAME = "workload.csv";

    private final Path directory;
    private final AtomicMove move;

    public CsvWorkloadExporter(Path directory) {
        this(directory, (source, target) -> Files.move(source, target, ATOMIC_MOVE, REPLACE_EXISTING));
    }

    CsvWorkloadExporter(Path directory, AtomicMove move) {
        this.directory = directory;
        this.move = move;
    }

    public void publish(WorkloadReport report) throws IOException {
        Files.createDirectories(directory);
        Path temporaryFile = Files.createTempFile(directory, "workload-", ".tmp");

        try {
            Files.writeString(temporaryFile, toCsv(report), StandardCharsets.UTF_8);
            move.replace(temporaryFile, directory.resolve(FILE_NAME));
        } catch (IOException | RuntimeException failure) {
            try {
                Files.deleteIfExists(temporaryFile);
            } catch (IOException cleanupFailure) {
                failure.addSuppressed(cleanupFailure);
            }
            throw failure;
        }
    }

    public Optional<byte[]> readPublished() throws IOException {
        try {
            return Optional.of(Files.readAllBytes(directory.resolve(FILE_NAME)));
        } catch (NoSuchFileException missingFile) {
            return Optional.empty();
        }
    }

    private String toCsv(WorkloadReport report) {
        StringBuilder csv = new StringBuilder("metric,count\r\n");
        for (TicketStatus status : TicketStatus.values()) {
            csv.append(status.name()).append(',').append(report.byStatus().get(status)).append("\r\n");
        }
        csv.append("OVERDUE,").append(report.overdueCount()).append("\r\n");
        return csv.toString();
    }

    @FunctionalInterface
    interface AtomicMove {
        void replace(Path source, Path target) throws IOException;
    }
}
