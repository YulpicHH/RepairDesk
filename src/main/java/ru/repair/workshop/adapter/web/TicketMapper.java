package ru.repair.workshop.adapter.web;

import org.springframework.stereotype.Component;
import ru.repair.workshop.domain.Ticket;

@Component
class TicketMapper {
    TicketResponse toResponse(Ticket ticket) {
        return new TicketResponse(ticket.id(), ticket.deviceName(), ticket.issueDescription(),
                ticket.priority(), ticket.status(), ticket.receivedAt(), ticket.dueAt(),
                ticket.technicianId(), ticket.resolution());
    }
}
