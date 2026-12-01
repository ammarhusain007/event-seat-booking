package com.example.booking.controller;

import com.example.booking.service.*;
import com.example.booking.dto.*;

import com.example.booking.dto.ApiModels.EventResponse;
import com.example.booking.dto.ApiModels.HoldResponse;
import com.example.booking.dto.ApiModels.SeatResponse;
import com.example.booking.dto.ApiModels.UserResponse;
import jakarta.validation.constraints.Pattern;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
@Validated
public class BookingController {
    private final BookingService booking;

    public BookingController(BookingService booking) {
        this.booking = booking;
    }

    @PostMapping("/users")
    public UserResponse createUser() {
        return booking.createUser();
    }

    @GetMapping("/events")
    public List<EventResponse> events() {
        return booking.events();
    }

    @GetMapping("/events/{eventId}/seats/available")
    public List<SeatResponse> availableSeats(@PathVariable long eventId) {
        return booking.availableSeats(eventId);
    }

    @PostMapping("/events/{eventId}/seats/{seatId}/hold")
    public HoldResponse hold(@PathVariable long eventId, @PathVariable long seatId,
                             @RequestHeader("X-User-Id") @Pattern(regexp = "User_\\d{5}") String userId) {
        return booking.hold(eventId, seatId, userId);
    }

    @PostMapping("/events/{eventId}/seats/{seatId}/confirm")
    public HoldResponse confirm(@PathVariable long eventId, @PathVariable long seatId,
                                @RequestHeader("X-User-Id") @Pattern(regexp = "User_\\d{5}") String userId) {
        return booking.confirm(eventId, seatId, userId);
    }
}
