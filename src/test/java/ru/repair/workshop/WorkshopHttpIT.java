package ru.repair.workshop;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "repair.sla.urgent=4h")
class WorkshopHttpIT {
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    @TempDir
    static Path exportDirectory;

    @LocalServerPort
    private int port;

    @DynamicPropertySource
    static void exportProperties(DynamicPropertyRegistry registry) {
        registry.add("repair.export.directory", () -> exportDirectory.toString());
    }

    @AfterAll
    static void closeHttpClient() {
        HTTP.close();
    }

    @Test
    void usesYamlDefaultsAndOverridesThroughTheRunningApplication() throws Exception {
        HttpResponse<String> urgent = create("URGENT");
        HttpResponse<String> normal = create(null);
        assertEquals(Duration.ofHours(4), repairTime(urgent.body()));
        assertEquals(Duration.ofHours(48), repairTime(normal.body()));

        HttpResponse<String> stored = request("GET", location(urgent), null);
        assertEquals(200, stored.statusCode());
        assertEquals(urgent.body(), stored.body());

        assertEquals("RECEIVED", JsonPath.read(request("GET", "/tickets/1", null).body(), "$.status"));
        assertEquals("IN_PROGRESS", JsonPath.read(request("GET", "/tickets/2", null).body(), "$.status"));
        assertEquals("READY", JsonPath.read(request("GET", "/tickets/3", null).body(), "$.status"));
    }

    @Test
    void checksStatusRequestBeforeTicketAndAssignmentInsideTheRunningApplication() throws Exception {
        HttpResponse<String> missingInput = request("PATCH", "/tickets/999999/status",
                "{\"status\":\"IN_PROGRESS\"}");
        assertProblem(missingInput, 400, "INVALID_REQUEST");

        HttpResponse<String> missingTicket = request("PATCH", "/tickets/999999/status", assignment(999));
        assertProblem(missingTicket, 404, "TICKET_NOT_FOUND");

        String path = location(create(null));
        assertProblem(request("PATCH", path + "/status", assignment(999)), 404, "TECHNICIAN_NOT_FOUND");
        assertEquals("RECEIVED", JsonPath.read(request("GET", path, null).body(), "$.status"));

        assertEquals(200, request("PATCH", path + "/status", assignment(1)).statusCode());
        assertProblem(request("PATCH", path + "/status", assignment(999)), 409, "INVALID_TRANSITION");
    }

    @Test
    void exactlyOneOfTwoConcurrentHttpAssignmentsWinsAndIsStored() throws Exception {
        String path = location(create(null));
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            List<Future<HttpResponse<String>>> pending = new ArrayList<>();
            for (int id : List.of(1, 2)) {
                pending.add(executor.submit(() -> {
                    ready.countDown();
                    if (!start.await(5, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("Start signal timed out.");
                    }
                    return request("PATCH", path + "/status", assignment(id));
                }));
            }

            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            var first = pending.get(0).get(10, TimeUnit.SECONDS);
            var second = pending.get(1).get(10, TimeUnit.SECONDS);
            assertEquals(List.of(200, 409), List.of(first.statusCode(), second.statusCode()).stream().sorted().toList());

            int winningId = first.statusCode() == 200 ? 1 : 2;
            var winner = winningId == 1 ? first : second;
            assertProblem(winningId == 1 ? second : first, 409, "INVALID_TRANSITION");
            assertEquals(winningId, JsonPath.<Integer>read(winner.body(), "$.technicianId"));

            var saved = request("GET", path, null);
            assertEquals(200, saved.statusCode());
            assertEquals("IN_PROGRESS", JsonPath.read(saved.body(), "$.status"));
            assertEquals(winningId, JsonPath.<Integer>read(saved.body(), "$.technicianId"));
        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void publishesCsvAndServesTheSameFileOverHttp() throws Exception {
        String csvPath = "/reports/workload/csv";
        HttpResponse<String> workload = request("GET", "/reports/workload", null);
        assertEquals(200, workload.statusCode());
        assertEquals(0, JsonPath.<Integer>read(workload.body(), "$.byStatus.ISSUED"));
        assertEquals(1, JsonPath.<Integer>read(workload.body(), "$.overdueCount"));

        assertProblem(request("GET", csvPath, null), 404, "REPORT_NOT_PUBLISHED");
        assertEquals(204, request("POST", csvPath, null).statusCode());

        HttpResponse<String> csv = request("GET", csvPath, null);
        assertEquals(200, csv.statusCode());
        assertEquals("text/csv;charset=UTF-8", csv.headers().firstValue("Content-Type").orElseThrow());
        assertTrue(csv.body().startsWith("metric,count\r\nRECEIVED,"));
        assertEquals(Files.readString(exportDirectory.resolve("workload.csv")), csv.body());
        assertTrue(csv.body().contains("\r\nOVERDUE,1\r\n"));
    }

    private HttpResponse<String> create(String priority) throws Exception {
        String body = priority == null ? """
                {"deviceName":"Laptop","issueDescription":"No power"}
                """ : """
                {"deviceName":"Laptop","issueDescription":"No power","priority":"%s"}
                """.formatted(priority);
        var response = request("POST", "/tickets", body);
        assertEquals(201, response.statusCode(), response.body());
        return response;
    }

    private HttpResponse<String> request(String method, String path, String body) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .timeout(Duration.ofSeconds(5));
        if (body != null) {
            builder.header("Content-Type", "application/json");
        }
        var request = builder.method(method, body == null
                ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body)).build();
        return HTTP.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static String assignment(int technicianId) {
        return "{\"status\":\"IN_PROGRESS\",\"technicianId\":" + technicianId + "}";
    }

    private static String location(HttpResponse<String> response) {
        return response.headers().firstValue("Location").orElseThrow();
    }

    private static Duration repairTime(String body) {
        return Duration.between(Instant.parse(JsonPath.read(body, "$.receivedAt")),
                Instant.parse(JsonPath.read(body, "$.dueAt")));
    }

    private static void assertProblem(HttpResponse<String> response, int status, String code) {
        assertEquals(status, response.statusCode(), response.body());
        assertTrue(response.headers().firstValue("Content-Type").orElseThrow()
                .startsWith("application/problem+json"));
        assertEquals(code, JsonPath.read(response.body(), "$.code"));
    }
}
