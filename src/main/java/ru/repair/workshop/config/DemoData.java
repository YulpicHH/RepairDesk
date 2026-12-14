package ru.repair.workshop.config;

import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import ru.repair.workshop.adapter.memory.InMemoryTechnicianRepository;
import ru.repair.workshop.application.TicketRepository;
import ru.repair.workshop.application.TicketService;
import ru.repair.workshop.domain.Priority;
import ru.repair.workshop.domain.Technician;
import ru.repair.workshop.domain.Ticket;
import ru.repair.workshop.domain.TicketStatus;

import java.time.Clock;
import java.time.Duration;
import java.time.ZoneOffset;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "repair.demo.enabled", havingValue = "true")
class DemoData {
    @Bean
    ApplicationRunner seedWorkshop(InMemoryTechnicianRepository technicians, TicketRepository tickets,
                                   TicketService service, Clock clock, SlaProperties sla) {
        return arguments -> {
            technicians.add(new Technician(1, "Анна Волкова"));
            technicians.add(new Technician(2, "Илья Соколов"));

            Clock historicalClock = Clock.fixed(
                    clock.instant().minus(sla.urgent()).minus(Duration.ofHours(1)), ZoneOffset.UTC);
            var historicalService = new TicketService(tickets, technicians, historicalClock,
                    sla.normal(), sla.urgent());
            historicalService.create("Ноутбук", "Устройство не включается", Priority.URGENT);

            Ticket phone = service.create("Телефон", "Повреждён разъём питания", Priority.NORMAL);
            service.changeStatus(phone.id(), TicketStatus.IN_PROGRESS, 1L, null);

            Ticket tablet = service.create("Планшет", "Не реагирует сенсор", Priority.NORMAL);
            service.changeStatus(tablet.id(), TicketStatus.IN_PROGRESS, 2L, null);
            service.changeStatus(tablet.id(), TicketStatus.READY, null, "Установлен новый сенсор");
        };
    }
}
