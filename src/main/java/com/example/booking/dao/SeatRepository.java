package com.example.booking.dao;

import com.example.booking.domain.*;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SeatRepository extends JpaRepository<Seat, Long> {
}
