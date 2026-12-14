package ru.repair.workshop.domain;

import java.time.Duration;
import java.time.Instant;

import static ru.repair.workshop.domain.WorkshopException.Code.INVALID_TRANSITION;

public record Ticket(
        long id,
        String deviceName,
        String issueDescription,
        Priority priority,
        TicketStatus status,
        Instant receivedAt,
        Instant dueAt,
        Long technicianId,
        String resolution
) {
    public static Ticket receive(long id, String deviceName, String issueDescription,
                                 Priority priority, Instant receivedAt, Duration repairTime) {
        return new Ticket(id, deviceName, issueDescription, priority, TicketStatus.RECEIVED,
                receivedAt, receivedAt.plus(repairTime), null, null);
    }

    public Ticket transitionTo(TicketStatus target, Long assignedTechnicianId, String workDone) {
        TicketStatus next = switch (status) {
            case RECEIVED -> TicketStatus.IN_PROGRESS;
            case IN_PROGRESS -> TicketStatus.READY;
            case READY -> TicketStatus.ISSUED;
            case ISSUED -> null;
        };
        if (target != next || next == null) {
            throw new WorkshopException(INVALID_TRANSITION,
                    "Ticket %d cannot move from %s to %s.".formatted(id, status, target));
        }

        return new Ticket(id, deviceName, issueDescription, priority, target, receivedAt, dueAt,
                target == TicketStatus.IN_PROGRESS ? assignedTechnicianId : technicianId,
                target == TicketStatus.READY ? workDone : resolution);
    }

    public boolean isOverdueAt(Instant now) {
        return (status == TicketStatus.RECEIVED || status == TicketStatus.IN_PROGRESS)
                && now.isAfter(dueAt);
    }
}
