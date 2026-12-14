package ru.repair.workshop.adapter.csv;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.repair.workshop.application.WorkloadReport;

import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static ru.repair.workshop.domain.TicketStatus.*;

class CsvWorkloadExporterTest {
    @TempDir
    Path directory;

    @Test
    void publishesAndReplacesTheCsvWithTheSpecifiedFormat() throws Exception {
        CsvWorkloadExporter exporter = new CsvWorkloadExporter(directory);
        assertTrue(exporter.readPublished().isEmpty());

        exporter.publish(report(10));
        exporter.publish(report(1));

        String expected = "metric,count\r\nRECEIVED,1\r\nIN_PROGRESS,0\r\nREADY,0\r\nISSUED,0\r\nOVERDUE,0\r\n";
        assertArrayEquals(expected.getBytes(StandardCharsets.UTF_8), exporter.readPublished().orElseThrow());
    }

    @Test
    void unsupportedAtomicMoveLeavesThePublishedFileReadableAndRemovesTheTemporaryFile() throws Exception {
        CsvWorkloadExporter exporter = new CsvWorkloadExporter(directory);
        exporter.publish(report(1));
        byte[] previous = exporter.readPublished().orElseThrow();

        CsvWorkloadExporter failingExporter = new CsvWorkloadExporter(directory, (source, target) -> {
            assertEquals(directory, source.getParent());
            assertEquals(directory, target.getParent());
            assertTrue(Files.readString(source).contains("RECEIVED,2"));
            throw new AtomicMoveNotSupportedException(source.toString(), target.toString(), "Simulated failure");
        });

        assertThrows(AtomicMoveNotSupportedException.class, () -> failingExporter.publish(report(2)));
        assertArrayEquals(previous, exporter.readPublished().orElseThrow());
        try (var files = Files.list(directory)) {
            assertEquals(1, files.count());
        }
    }

    private static WorkloadReport report(long received) {
        return new WorkloadReport(Map.of(RECEIVED, received, IN_PROGRESS, 0L, READY, 0L, ISSUED, 0L), 0);
    }
}
