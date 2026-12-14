package ru.repair.workshop.adapter.web;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.repair.workshop.adapter.csv.CsvWorkloadExporter;
import ru.repair.workshop.application.WorkloadReport;
import ru.repair.workshop.application.WorkloadService;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;

@RestController
@RequestMapping("/reports/workload")
class WorkloadController {
    private static final Logger LOG = LoggerFactory.getLogger(WorkloadController.class);

    private final WorkloadService workload;
    private final CsvWorkloadExporter exporter;

    WorkloadController(WorkloadService workload, CsvWorkloadExporter exporter) {
        this.workload = workload;
        this.exporter = exporter;
    }

    @GetMapping
    WorkloadReport report() {
        return workload.report();
    }

    @PostMapping("/csv")
    ResponseEntity<Void> publishCsv() throws IOException {
        exporter.publish(workload.report());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/csv")
    ResponseEntity<?> getCsv() throws IOException {
        var published = exporter.readPublished();
        if (published.isEmpty()) {
            return ResponseEntity.of(ProblemHandler.problem(HttpStatus.NOT_FOUND,
                    "REPORT_NOT_PUBLISHED", "The CSV report has not been published.")).build();
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, "text/csv;charset=UTF-8")
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(CsvWorkloadExporter.FILE_NAME).toString())
                .body(published.get());
    }

    @ExceptionHandler(IOException.class)
    ProblemDetail handleCsvError(IOException error) {
        LOG.error("CSV report operation failed", error);
        String detail = error instanceof AtomicMoveNotSupportedException
                ? "The export directory does not support atomic file moves."
                : "The CSV report could not be read or published.";
        return ProblemHandler.problem(HttpStatus.INTERNAL_SERVER_ERROR, "REPORT_IO_ERROR", detail);
    }
}
