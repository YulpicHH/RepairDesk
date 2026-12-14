package ru.repair.workshop.domain;

import java.util.Objects;

public final class WorkshopException extends RuntimeException {
    public enum Code {
        INVALID_REQUEST,
        TICKET_NOT_FOUND,
        TECHNICIAN_NOT_FOUND,
        INVALID_TRANSITION
    }

    private final Code code;

    public WorkshopException(Code code, String message) {
        super(message);
        this.code = Objects.requireNonNull(code);
    }

    public Code code() {
        return code;
    }
}
