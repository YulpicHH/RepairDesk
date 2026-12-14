package ru.repair.workshop.adapter.web;

import ru.repair.workshop.domain.Priority;
import ru.repair.workshop.domain.TicketStatus;

import java.time.Instant;

public record TicketResponse(long id, String deviceName, String issueDescription, Priority priority,
                             TicketStatus status, Instant receivedAt, Instant dueAt,
                             Long technicianId, String resolution) {
}
