package ru.innopolis.reviews.application;

public interface AuditStore {
    void append(AuditRecord record);
}
