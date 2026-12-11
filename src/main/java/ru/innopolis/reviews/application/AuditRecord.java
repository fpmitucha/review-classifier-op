package ru.innopolis.reviews.application;

public record AuditRecord(String processedAt, Result result) {}
