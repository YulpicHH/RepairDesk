package ru.repair.workshop.adapter.memory;

import org.springframework.stereotype.Repository;
import ru.repair.workshop.application.TechnicianRepository;
import ru.repair.workshop.domain.Technician;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

@Repository
public class InMemoryTechnicianRepository implements TechnicianRepository {
    private final ConcurrentMap<Long, Technician> technicians = new ConcurrentHashMap<>();

    public void add(Technician technician) {
        technicians.put(technician.id(), technician);
    }

    @Override
    public boolean exists(long id) {
        return technicians.containsKey(id);
    }
}
