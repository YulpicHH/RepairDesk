package ru.repair.workshop.application;

import ru.repair.workshop.domain.Ticket;
import ru.repair.workshop.domain.TicketStatus;

import java.time.Clock;
import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public class WorkloadService {
    private final TicketRepository tickets;
    private final Clock clock;

    public WorkloadService(TicketRepository tickets, Clock clock) {
        this.tickets = tickets;
        this.clock = clock;
    }

    public WorkloadReport report() {
        List<Ticket> snapshot = tickets.findAll();
        Instant now = clock.instant();
        Map<TicketStatus, Long> counts = snapshot.stream().collect(
                Collectors.groupingBy(Ticket::status, () -> new EnumMap<>(TicketStatus.class),
                        Collectors.counting()));
        for (TicketStatus status : TicketStatus.values()) {
            counts.putIfAbsent(status, 0L);
        }

        long overdue = snapshot.stream().filter(ticket -> ticket.isOverdueAt(now)).count();
        return new WorkloadReport(Map.copyOf(counts), overdue);
    }
}
