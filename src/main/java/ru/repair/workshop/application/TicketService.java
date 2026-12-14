package ru.repair.workshop.application;

import ru.repair.workshop.domain.Priority;
import ru.repair.workshop.domain.Ticket;
import ru.repair.workshop.domain.TicketStatus;
import ru.repair.workshop.domain.WorkshopException;

import java.time.Clock;
import java.time.Duration;
import java.util.Comparator;
import java.util.List;

import static ru.repair.workshop.domain.WorkshopException.Code.INVALID_REQUEST;
import static ru.repair.workshop.domain.WorkshopException.Code.TECHNICIAN_NOT_FOUND;
import static ru.repair.workshop.domain.WorkshopException.Code.TICKET_NOT_FOUND;

public class TicketService {
    private static final Comparator<Ticket> QUEUE_ORDER = Comparator.comparing(Ticket::priority)
            .thenComparing(Ticket::receivedAt)
            .thenComparingLong(Ticket::id);

    private final TicketRepository tickets;
    private final TechnicianRepository technicians;
    private final Clock clock;
    private final Duration normalRepairTime;
    private final Duration urgentRepairTime;

    public TicketService(TicketRepository tickets, TechnicianRepository technicians, Clock clock,
                         Duration normalRepairTime, Duration urgentRepairTime) {
        this.tickets = tickets;
        this.technicians = technicians;
        this.clock = clock;
        this.normalRepairTime = normalRepairTime;
        this.urgentRepairTime = urgentRepairTime;
    }

    public Ticket create(String deviceName, String issueDescription, Priority priority) {
        requireText(deviceName, "deviceName");
        requireText(issueDescription, "issueDescription");
        Priority effectivePriority = priority == null ? Priority.NORMAL : priority;
        Duration repairTime = effectivePriority == Priority.URGENT ? urgentRepairTime : normalRepairTime;
        Ticket ticket = Ticket.receive(tickets.nextId(), deviceName, issueDescription,
                effectivePriority, clock.instant(), repairTime);
        tickets.add(ticket);
        return ticket;
    }

    public Ticket get(long id) {
        return tickets.find(id).orElseThrow(() -> missingTicket(id));
    }

    public List<Ticket> list(TicketStatus status, Priority priority) {
        return tickets.findAll().stream()
                .filter(ticket -> status == null || ticket.status() == status)
                .filter(ticket -> priority == null || ticket.priority() == priority)
                .sorted(QUEUE_ORDER)
                .toList();
    }

    public Ticket changeStatus(long id, TicketStatus status, Long technicianId, String resolution) {
        if (status == null) {
            throw new WorkshopException(INVALID_REQUEST, "status is required.");
        }
        if (status == TicketStatus.IN_PROGRESS && technicianId == null) {
            throw new WorkshopException(INVALID_REQUEST, "technicianId is required for IN_PROGRESS.");
        }
        if (status == TicketStatus.READY) {
            requireText(resolution, "resolution");
        }

        return tickets.update(id, current -> {
            Ticket updated = current.transitionTo(status, technicianId, resolution);
            if (status == TicketStatus.IN_PROGRESS && !technicians.exists(technicianId)) {
                throw new WorkshopException(TECHNICIAN_NOT_FOUND,
                        "Technician %d was not found.".formatted(technicianId));
            }
            return updated;
        }).orElseThrow(() -> missingTicket(id));
    }

    private static void requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new WorkshopException(INVALID_REQUEST, field + " must not be blank.");
        }
    }

    private static WorkshopException missingTicket(long id) {
        return new WorkshopException(TICKET_NOT_FOUND, "Ticket %d was not found.".formatted(id));
    }
}
