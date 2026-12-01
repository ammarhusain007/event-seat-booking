package com.example.booking.dao;

import com.example.booking.domain.*;

import org.springframework.data.jpa.repository.JpaRepository;

public interface EventSeatRepository extends JpaRepository<EventSeat, EventSeatId> {
    long countByIdEventId(Long eventId);
}
