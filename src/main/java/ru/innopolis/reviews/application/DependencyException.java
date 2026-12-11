package ru.innopolis.reviews.application;

public final class DependencyException extends RuntimeException {
    private static final long serialVersionUID = 1L;
    public DependencyException(String message) { super(message); }
    public DependencyException(String message, Throwable cause) { super(message, cause); }
}
