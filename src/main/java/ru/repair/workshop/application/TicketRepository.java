package ru.repair.workshop.application;

import ru.repair.workshop.domain.Ticket;

import java.util.List;
import java.util.Optional;
import java.util.function.UnaryOperator;

public interface TicketRepository {
    long nextId();

    void add(Ticket ticket);

    Optional<Ticket> find(long id);

    List<Ticket> findAll();

    // Apply the change atomically to the current ticket. Leave it unchanged if the change throws.
    Optional<Ticket> update(long id, UnaryOperator<Ticket> change);
}
