package ru.repair.workshop.application;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.repair.workshop.domain.Priority;
import ru.repair.workshop.domain.Ticket;
import ru.repair.workshop.domain.TicketStatus;
import ru.repair.workshop.domain.WorkshopException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.*;
import static ru.repair.workshop.domain.Priority.NORMAL;
import static ru.repair.workshop.domain.Priority.URGENT;
import static ru.repair.workshop.domain.TicketStatus.*;
import static ru.repair.workshop.domain.WorkshopException.Code.*;

class TicketServiceTest {
    private static final Instant NOW = Instant.parse("2026-01-10T12:00:00Z");
    private static final Duration NORMAL_SLA = Duration.ofHours(48);
    private static final Duration URGENT_SLA = Duration.ofHours(8);

    private TicketRepository repository;
    private TicketService service;

    @BeforeEach
    void setUp() {
        repository = new StubTickets();
        service = serviceAt(NOW);
    }

    @Test
    void calculatesBothDeadlinesUsingTheFixedClock() {
        Ticket normal = create(service, null);
        Ticket urgent = create(service, URGENT);

        assertEquals(NORMAL, normal.priority());
        assertEquals(NOW, normal.receivedAt());
        assertEquals(NOW.plus(NORMAL_SLA), normal.dueAt());
        assertEquals(NOW, urgent.receivedAt());
        assertEquals(NOW.plus(URGENT_SLA), urgent.dueAt());
    }

    @Test
    void overdueStartsAfterTheDeadlineAndOnlyAppliesToActiveTickets() {
        Ticket received = create(service, URGENT);
        Ticket assigned = create(service, URGENT);
        service.changeStatus(assigned.id(), IN_PROGRESS, 1L, null);
        Ticket ready = create(service, URGENT);
        service.changeStatus(ready.id(), IN_PROGRESS, 1L, null);
        service.changeStatus(ready.id(), READY, null, "Replaced screen");
        Ticket issued = create(service, URGENT);
        service.changeStatus(issued.id(), IN_PROGRESS, 1L, null);
        service.changeStatus(issued.id(), READY, null, "Replaced battery");
        service.changeStatus(issued.id(), ISSUED, null, null);

        assertEquals(0, workloadAt(received.dueAt()).overdueCount());
        WorkloadReport late = workloadAt(received.dueAt().plusNanos(1));
        assertEquals(2, late.overdueCount());
        assertEquals(Map.of(RECEIVED, 1L, IN_PROGRESS, 1L, READY, 1L, ISSUED, 1L), late.byStatus());
    }

    @Test
    void completesLifecycleAndKeepsAssignmentResolutionAndOriginalDeadline() {
        Ticket opened = create(service, NORMAL);
        assertEquals(RECEIVED, opened.status());
        assertNull(opened.technicianId());
        assertNull(opened.resolution());

        Ticket assigned = service.changeStatus(opened.id(), IN_PROGRESS, 1L, null);
        assertEquals(IN_PROGRESS, assigned.status());
        assertEquals(1L, assigned.technicianId());

        Ticket repaired = service.changeStatus(opened.id(), READY, 2L, "Replaced display");
        assertEquals(READY, repaired.status());
        assertEquals(1L, repaired.technicianId());

        Ticket issued = service.changeStatus(opened.id(), ISSUED, null, null);
        assertEquals(ISSUED, issued.status());
        assertEquals(1L, issued.technicianId());
        assertEquals("Replaced display", issued.resolution());
        assertEquals(opened.dueAt(), issued.dueAt());
        assertEquals(opened.receivedAt(), issued.receivedAt());
        assertEquals(issued, service.get(opened.id()));
    }

    @Test
    void validatesRequestThenTicketThenTransitionThenTechnician() {
        Ticket ticket = create(service, null);
        assertCode(INVALID_REQUEST, () -> service.changeStatus(100, IN_PROGRESS, null, null));
        assertCode(INVALID_REQUEST, () -> service.changeStatus(ticket.id(), READY, null, " \t"));
        assertCode(TICKET_NOT_FOUND, () -> service.changeStatus(100, IN_PROGRESS, 99L, null));
        assertCode(INVALID_TRANSITION, () -> service.changeStatus(ticket.id(), ISSUED, null, null));
        assertCode(TECHNICIAN_NOT_FOUND, () -> service.changeStatus(ticket.id(), IN_PROGRESS, 99L, null));
        assertEquals(ticket, service.get(ticket.id()));

        Ticket assigned = service.changeStatus(ticket.id(), IN_PROGRESS, 1L, null);
        assertCode(INVALID_TRANSITION, () -> service.changeStatus(ticket.id(), IN_PROGRESS, 99L, null));
        assertCode(INVALID_TRANSITION, () -> service.changeStatus(ticket.id(), RECEIVED, null, null));
        assertEquals(assigned, service.get(ticket.id()));
    }

    @Test
    void combinesFiltersAndSortsByPriorityThenIntakeTimeThenId() {
        Ticket normal = create(serviceAt(NOW.minusSeconds(30)), NORMAL);
        Ticket lateUrgent = create(serviceAt(NOW.plusSeconds(30)), URGENT);
        Ticket firstUrgent = create(service, URGENT);
        Ticket secondUrgent = create(service, URGENT);
        Ticket assigned = service.changeStatus(lateUrgent.id(), IN_PROGRESS, 1L, null);

        assertEquals(List.of(firstUrgent, secondUrgent, assigned, normal), service.list(null, null));
        assertEquals(List.of(firstUrgent, secondUrgent), service.list(RECEIVED, URGENT));
        assertEquals(List.of(normal), service.list(RECEIVED, NORMAL));
        assertEquals(List.of(assigned), service.list(IN_PROGRESS, null));
    }

    @Test
    void emptyReportContainsAllFourStatusesWithZeroCounts() {
        WorkloadReport report = workloadAt(NOW);
        assertEquals(Map.of(RECEIVED, 0L, IN_PROGRESS, 0L, READY, 0L, ISSUED, 0L), report.byStatus());
        assertEquals(0, report.overdueCount());
    }

    private TicketService serviceAt(Instant instant) {
        return new TicketService(repository, id -> id == 1 || id == 2,
                Clock.fixed(instant, ZoneOffset.UTC), NORMAL_SLA, URGENT_SLA);
    }

    private WorkloadReport workloadAt(Instant instant) {
        return new WorkloadService(repository, Clock.fixed(instant, ZoneOffset.UTC)).report();
    }

    private static Ticket create(TicketService service, Priority priority) {
        return service.create("Phone", "Broken screen", priority);
    }

    private static void assertCode(WorkshopException.Code code, Runnable action) {
        assertEquals(code, assertThrows(WorkshopException.class, action::run).code());
    }

    private static class StubTickets implements TicketRepository {
        private final Map<Long, Ticket> entries = new LinkedHashMap<>();
        private long sequence;

        @Override
        public long nextId() {
            return ++sequence;
        }

        @Override
        public void add(Ticket ticket) {
            entries.put(ticket.id(), ticket);
        }

        @Override
        public Optional<Ticket> find(long id) {
            return Optional.ofNullable(entries.get(id));
        }

        @Override
        public List<Ticket> findAll() {
            return List.copyOf(entries.values());
        }

        @Override
        public Optional<Ticket> update(long id, UnaryOperator<Ticket> change) {
            return Optional.ofNullable(entries.computeIfPresent(id, (key, ticket) -> change.apply(ticket)));
        }
    }
}
