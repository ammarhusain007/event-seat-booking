package com.example.booking.demo;

import com.example.booking.dao.*;
import com.example.booking.domain.*;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Configuration
public class DemoData {
    @Bean
    ApplicationRunner loadDemoData(EventRepository events,
                                   SeatRepository seats,
                                   EventSeatRepository eventSeats,
                                   SeatHoldRepository holds,
                                   TransactionTemplate transactions,
                                   @Value("${booking.seat-count:500}") int seatCount) {
        return args -> transactions.executeWithoutResult(transaction -> {
            if (events.count() > 0) return;
            OffsetDateTime now = OffsetDateTime.now();
            Event event = events.saveAndFlush(new Event("Community Gathering", now, EventStatus.OPEN));
            for (int i = 1; i <= seatCount; i++) {
                Seat seat = seats.saveAndFlush(new Seat("A-%03d".formatted(i), "General"));
                EventSeatId key = new EventSeatId(event.getId(), seat.getId());
                eventSeats.save(new EventSeat(event, seat, BigDecimal.ZERO));
                holds.save(new SeatHold(key, BookingStatus.AVAILABLE, now));
            }
        });
    }
}
