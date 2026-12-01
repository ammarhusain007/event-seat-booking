package com.example.booking.dao;

import com.example.booking.domain.*;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;

public interface SeatHoldRepository extends JpaRepository<SeatHold, EventSeatId> {
    List<SeatHold> findAllByStatus(BookingStatus status);

    List<SeatHold> findByIdEventIdAndStatusAndHeldUntilLessThanEqual(
            Long eventId, BookingStatus status, OffsetDateTime cutoff);

    List<SeatHold> findByStatusAndHeldUntilLessThanEqual(BookingStatus status, OffsetDateTime cutoff);

    List<SeatHold> findByUserIdAndStatus(String userId, BookingStatus status);

    boolean existsByUserIdAndStatus(String userId, BookingStatus status);

    @Query(value = "SELECT s.id AS seatId, s.seat_number AS seatNumber, s.section_name AS section, es.price AS price " +
            "FROM event_seats es JOIN seat_master s ON s.id=es.seat_id " +
            "JOIN seat_holds h ON h.event_id=es.event_id AND h.seat_id=es.seat_id " +
            "WHERE es.event_id=:eventId AND h.status='AVAILABLE' ORDER BY s.id", nativeQuery = true)
    List<AvailableSeatProjection> findAvailableSeats(@Param("eventId") Long eventId);
}
