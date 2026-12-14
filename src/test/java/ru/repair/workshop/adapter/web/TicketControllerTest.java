package ru.repair.workshop.adapter.web;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import ru.repair.workshop.application.TicketService;
import ru.repair.workshop.domain.Priority;
import ru.repair.workshop.domain.Ticket;
import ru.repair.workshop.domain.TicketStatus;
import ru.repair.workshop.domain.WorkshopException;

import java.time.Duration;
import java.time.Instant;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(TicketController.class)
@Import({TicketMapper.class, RequestJsonConfiguration.class})
class TicketControllerTest {
    private static final Ticket TICKET = Ticket.receive(7, "Laptop", "No power",
            Priority.NORMAL, Instant.parse("2026-01-10T12:00:00Z"), Duration.ofHours(48));

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private TicketService tickets;

    @Test
    void createReturns201LocationAndTicket() throws Exception {
        when(tickets.create("Laptop", "No power", null)).thenReturn(TICKET);

        mvc.perform(post("/tickets").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"deviceName":"Laptop","issueDescription":"No power"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/tickets/7"))
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.status").value("RECEIVED"))
                .andExpect(jsonPath("$.dueAt").value("2026-01-12T12:00:00Z"));
    }

    @Test
    void patchReturnsChangedTicket() throws Exception {
        when(tickets.changeStatus(7, TicketStatus.IN_PROGRESS, 1L, null))
                .thenReturn(TICKET.transitionTo(TicketStatus.IN_PROGRESS, 1L, null));

        mvc.perform(patch("/tickets/7/status").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"IN_PROGRESS","technicianId":1}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.technicianId").value(1));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{", "{}",
            "{\"deviceName\":\"  \",\"issueDescription\":\"No power\"}",
            "{\"deviceName\":123,\"issueDescription\":\"No power\"}",
            "{\"deviceName\":\"Laptop\",\"issueDescription\":\"   \"}",
            "{\"deviceName\":\"Laptop\",\"issueDescription\":\"No power\",\"priority\":\"ASAP\"}",
            "{\"deviceName\":\"Laptop\",\"issueDescription\":\"No power\",\"priority\":1}",
            "{\"deviceName\":\"Laptop\",\"issueDescription\":\"No power\"} {}"
    })
    void invalidCreateReturnsProblem(String body) throws Exception {
        mvc.perform(post("/tickets").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        verifyNoInteractions(tickets);
    }

    @Test
    void unknownEnumsInFilterAndPatchReturn400() throws Exception {
        mvc.perform(get("/tickets").param("priority", "ASAP"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        mvc.perform(get("/tickets").param("status", ""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        mvc.perform(patch("/tickets/7/status").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DONE\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        verifyNoInteractions(tickets);
    }

    @Test
    void missingTicketReturns404() throws Exception {
        when(tickets.get(99)).thenThrow(new WorkshopException(
                WorkshopException.Code.TICKET_NOT_FOUND, "Missing ticket."));

        mvc.perform(get("/tickets/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("TICKET_NOT_FOUND"));
    }

    @Test
    void invalidTransitionReturns409() throws Exception {
        when(tickets.changeStatus(7, TicketStatus.ISSUED, null, null))
                .thenThrow(new WorkshopException(WorkshopException.Code.INVALID_TRANSITION, "Wrong status."));

        mvc.perform(patch("/tickets/7/status").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ISSUED\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_TRANSITION"));
    }
}
