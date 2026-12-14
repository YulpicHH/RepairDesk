package ru.repair.workshop.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import ru.repair.workshop.adapter.csv.CsvWorkloadExporter;
import ru.repair.workshop.application.TechnicianRepository;
import ru.repair.workshop.application.TicketRepository;
import ru.repair.workshop.application.TicketService;
import ru.repair.workshop.application.WorkloadService;

import java.time.Clock;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({SlaProperties.class, ExportProperties.class})
public class WorkshopConfiguration {
    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    TicketService ticketService(TicketRepository tickets, TechnicianRepository technicians,
                                Clock clock, SlaProperties sla) {
        return new TicketService(tickets, technicians, clock, sla.normal(), sla.urgent());
    }

    @Bean
    WorkloadService workloadService(TicketRepository tickets, Clock clock) {
        return new WorkloadService(tickets, clock);
    }

    @Bean
    CsvWorkloadExporter csvWorkloadExporter(ExportProperties properties) {
        return new CsvWorkloadExporter(properties.directory());
    }
}
