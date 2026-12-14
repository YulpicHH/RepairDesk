package ru.repair.workshop.adapter.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.repair.workshop.application.TicketService;
import ru.repair.workshop.domain.Priority;
import ru.repair.workshop.domain.TicketStatus;
import ru.repair.workshop.domain.WorkshopException;

import java.net.URI;
import java.util.List;

import static ru.repair.workshop.domain.WorkshopException.Code.INVALID_REQUEST;

@RestController
@RequestMapping("/tickets")
class TicketController {
    private final TicketService tickets;
    private final TicketMapper mapper;

    TicketController(TicketService tickets, TicketMapper mapper) {
        this.tickets = tickets;
        this.mapper = mapper;
    }

    @PostMapping
    ResponseEntity<TicketResponse> create(@Valid @RequestBody CreateTicketRequest request) {
        TicketResponse ticket = mapper.toResponse(
                tickets.create(request.deviceName(), request.issueDescription(), request.priority()));
        return ResponseEntity.created(URI.create("/tickets/" + ticket.id())).body(ticket);
    }

    @GetMapping("/{id}")
    TicketResponse get(@PathVariable long id) {
        return mapper.toResponse(tickets.get(id));
    }

    @GetMapping
    List<TicketResponse> list(@RequestParam(required = false) String status,
                              @RequestParam(required = false) String priority) {
        return tickets.list(parseFilter(TicketStatus.class, status, "status"),
                        parseFilter(Priority.class, priority, "priority"))
                .stream().map(mapper::toResponse).toList();
    }

    @PatchMapping("/{id}/status")
    TicketResponse changeStatus(@PathVariable long id, @Valid @RequestBody ChangeStatusRequest request) {
        return mapper.toResponse(
                tickets.changeStatus(id, request.status(), request.technicianId(), request.resolution()));
    }

    private static <E extends Enum<E>> E parseFilter(Class<E> type, String value, String name) {
        if (value == null) {
            return null;
        }
        try {
            return Enum.valueOf(type, value);
        } catch (IllegalArgumentException error) {
            throw new WorkshopException(INVALID_REQUEST, "Invalid value for " + name + ".");
        }
    }

    record CreateTicketRequest(@NotBlank String deviceName, @NotBlank String issueDescription,
                               Priority priority) {
    }

    record ChangeStatusRequest(@NotNull TicketStatus status, Long technicianId, String resolution) {
    }
}
