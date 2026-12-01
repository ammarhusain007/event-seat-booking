package com.example.booking.service;

import org.springframework.http.HttpStatus;

public class BookingException extends RuntimeException {
    private final HttpStatus status;

    public BookingException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }
}
