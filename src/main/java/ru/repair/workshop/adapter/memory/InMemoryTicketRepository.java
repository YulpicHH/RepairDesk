package ru.repair.workshop.adapter.memory;

import org.springframework.stereotype.Repository;
import ru.repair.workshop.application.TicketRepository;
import ru.repair.workshop.domain.Ticket;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.UnaryOperator;

@Repository
public class InMemoryTicketRepository implements TicketRepository {
    private final ConcurrentMap<Long, Ticket> tickets = new ConcurrentHashMap<>();
    private final AtomicLong ids = new AtomicLong();

    @Override
    public long nextId() {
        return ids.incrementAndGet();
    }

    @Override
    public void add(Ticket ticket) {
        if (tickets.putIfAbsent(ticket.id(), ticket) != null) {
            throw new IllegalStateException("Ticket ID already exists: " + ticket.id());
        }
    }

    @Override
    public Optional<Ticket> find(long id) {
        return Optional.ofNullable(tickets.get(id));
    }

    @Override
    public List<Ticket> findAll() {
        return List.copyOf(tickets.values());
    }

    @Override
    public Optional<Ticket> update(long id, UnaryOperator<Ticket> change) {
        return Optional.ofNullable(tickets.computeIfPresent(id, (key, current) -> change.apply(current)));
    }
}
