package com.example.booking.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public final class ApiModels {
    private ApiModels() {}

    public record UserResponse(String userId) {}
    public record EventResponse(long eventId, String name, OffsetDateTime opensAt, String status, int seatCount) {}
    public record SeatResponse(long seatId, String seatNumber, String section, BigDecimal price) {}
    public record HoldResponse(long eventId, long seatId, String seatNumber, String status,
                               String userId, OffsetDateTime heldUntil) {}
    public record ErrorResponse(String error, String message) {}
}
