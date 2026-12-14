package ru.repair.workshop.application;

import ru.repair.workshop.domain.TicketStatus;

import java.util.Map;

public record WorkloadReport(Map<TicketStatus, Long> byStatus, long overdueCount) {
}
