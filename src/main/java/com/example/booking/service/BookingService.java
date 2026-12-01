package com.example.booking.service;

import com.example.booking.dao.*;
import com.example.booking.domain.*;
import com.example.booking.dto.*;

import com.example.booking.dto.ApiModels.EventResponse;
import com.example.booking.dto.ApiModels.HoldResponse;
import com.example.booking.dto.ApiModels.SeatResponse;
import com.example.booking.dto.ApiModels.UserResponse;
import jakarta.persistence.OptimisticLockException;
import jakarta.persistence.EntityManager;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.function.Supplier;

@Service
public class BookingService {
    private static final int MAX_OPTIMISTIC_ATTEMPTS = 4;
    private final EventRepository events;
    private final SeatRepository seats;
    private final EventSeatRepository eventSeats;
    private final SeatHoldRepository holds;
    private final BookingUserRepository users;
    private final EntityManager entityManager;
    private final TransactionTemplate transactions;
    private final Duration holdDuration;
    private final SecureRandom random = new SecureRandom();

    public BookingService(EventRepository events,
                          SeatRepository seats,
                          EventSeatRepository eventSeats,
                          SeatHoldRepository holds,
                          BookingUserRepository users,
                          EntityManager entityManager,
                          PlatformTransactionManager transactionManager,
                          @Value("${booking.hold-duration:PT5M}") Duration holdDuration) {
        this.events = events;
        this.seats = seats;
        this.eventSeats = eventSeats;
        this.holds = holds;
        this.users = users;
        this.entityManager = entityManager;
        this.transactions = new TransactionTemplate(transactionManager);
        this.holdDuration = holdDuration;
    }

    public UserResponse createUser() {
        for (int attempt = 0; attempt < 16; attempt++) {
            String id = "User_%05d".formatted(random.nextInt(100_000));
            try {
                UserResponse created = transactions.execute(status -> {
                    if (users.count() >= 100_000) {
                        throw new BookingException(HttpStatus.SERVICE_UNAVAILABLE,
                                "No user identifiers remain; restart the in-memory service");
                    }
                    if (users.existsById(id)) return null;
                    users.saveAndFlush(new BookingUser(id, OffsetDateTime.now()));
                    return new UserResponse(id);
                });
                if (created != null) return created;
            } catch (DataIntegrityViolationException collision) {
                // A concurrently generated identical ID loses the database's primary-key race; generate another.
            }
        }
        throw new BookingException(HttpStatus.SERVICE_UNAVAILABLE, "Could not allocate a unique user ID; retry");
    }

    public List<EventResponse> events() {
        return transactions.execute(status -> events.findAllByOrderByIdAsc().stream()
                .map(event -> new EventResponse(event.getId(), event.getName(), event.getOpensAt(),
                        event.getStatus().name(), Math.toIntExact(eventSeats.countByIdEventId(event.getId()))))
                .toList());
    }

    public List<SeatResponse> availableSeats(long eventId) {
        return withOptimisticRetry(() -> transactions.execute(status -> {
            requireOpenEvent(eventId);
            expireEvent(eventId, OffsetDateTime.now());
            entityManager.flush();
            return holds.findAvailableSeats(eventId).stream()
                    .map(seat -> new SeatResponse(seat.getSeatId(), seat.getSeatNumber(), seat.getSection(), seat.getPrice()))
                    .toList();
        }));
    }

    public HoldResponse hold(long eventId, long seatId, String userId) {
        return withOptimisticRetry(() -> transactions.execute(status -> {
            validateUser(userId);
            requireOpenEvent(eventId);
            OffsetDateTime now = OffsetDateTime.now();
            expireEvent(eventId, now);

            EventSeatId key = new EventSeatId(eventId, seatId);
            SeatHold target = holds.findById(key).orElseThrow(() -> {
                if (!events.existsById(eventId)) return new BookingException(HttpStatus.NOT_FOUND, "Event not found");
                return new BookingException(HttpStatus.NOT_FOUND, "Seat does not belong to this event");
            });
            if (target.getStatus() != BookingStatus.AVAILABLE) {
                throw new BookingException(HttpStatus.CONFLICT, "Seat is not available");
            }

            BookingUser user = users.findById(userId)
                    .orElseThrow(() -> new BookingException(HttpStatus.BAD_REQUEST, "Use a userId returned by POST /api/users"));
            if (holds.existsByUserIdAndStatus(userId, BookingStatus.CONFIRMED)) {
                throw new BookingException(HttpStatus.CONFLICT, "This user already has a confirmed seat");
            }

            // Touching the versioned user row serializes cross-seat and cross-event selections for this user.
            user.touch(now);
            holds.findByUserIdAndStatus(userId, BookingStatus.HELD)
                    .forEach(previous -> previous.release(now));
            target.hold(userId, now.plus(holdDuration), now);
            entityManager.flush();
            return holdResponse(target);
        }));
    }

    public HoldResponse confirm(long eventId, long seatId, String userId) {
        return withOptimisticRetry(() -> transactions.execute(status -> {
            validateUser(userId);
            requireOpenEvent(eventId);
            OffsetDateTime now = OffsetDateTime.now();
            expireEvent(eventId, now);
            SeatHold hold = holds.findById(new EventSeatId(eventId, seatId)).orElseThrow(() -> {
                if (!events.existsById(eventId)) return new BookingException(HttpStatus.NOT_FOUND, "Event not found");
                return new BookingException(HttpStatus.NOT_FOUND, "Seat does not belong to this event");
            });
            if (hold.getStatus() != BookingStatus.HELD || !userId.equals(hold.getUserId())
                    || hold.getHeldUntil() == null || !hold.getHeldUntil().isAfter(now)) {
                throw new BookingException(HttpStatus.CONFLICT,
                        "This seat is not currently held by you, or the hold has expired");
            }

            BookingUser user = users.findById(userId)
                    .orElseThrow(() -> new BookingException(HttpStatus.BAD_REQUEST, "Use a userId returned by POST /api/users"));
            user.touch(now);
            hold.confirm(now);
            entityManager.flush();
            return holdResponse(hold);
        }));
    }

    @Scheduled(fixedDelayString = "${booking.cleanup-interval:PT10S}")
    public void releaseExpiredHolds() {
        withOptimisticRetry(() -> transactions.execute(status -> {
            expireAll(OffsetDateTime.now());
            return null;
        }));
    }

    private void expireEvent(long eventId, OffsetDateTime now) {
        holds.findByIdEventIdAndStatusAndHeldUntilLessThanEqual(eventId, BookingStatus.HELD, now)
                .forEach(hold -> hold.release(now));
    }

    private void expireAll(OffsetDateTime now) {
        holds.findByStatusAndHeldUntilLessThanEqual(BookingStatus.HELD, now)
                .forEach(hold -> hold.release(now));
    }

    private void requireOpenEvent(long eventId) {
        Event event = events.findById(eventId)
                .orElseThrow(() -> new BookingException(HttpStatus.NOT_FOUND, "Event not found"));
        if (event.getStatus() != EventStatus.OPEN) {
            throw new BookingException(HttpStatus.CONFLICT, "Event is not open for booking");
        }
    }

    private void validateUser(String userId) {
        if (userId == null || !userId.matches("User_\\d{5}") || !users.existsById(userId)) {
            throw new BookingException(HttpStatus.BAD_REQUEST, "Use a userId returned by POST /api/users");
        }
    }

    private HoldResponse holdResponse(SeatHold hold) {
        Seat seat = seats.findById(hold.getId().getSeatId())
                .orElseThrow(() -> new BookingException(HttpStatus.NOT_FOUND, "Seat does not belong to this event"));
        return new HoldResponse(hold.getId().getEventId(), hold.getId().getSeatId(), seat.getSeatNumber(),
                hold.getStatus().name(), hold.getUserId(), hold.getHeldUntil());
    }

    private <T> T withOptimisticRetry(Supplier<T> operation) {
        for (int attempt = 1; ; attempt++) {
            try {
                return operation.get();
            } catch (RuntimeException ex) {
                if (!isOptimisticConflict(ex)) throw ex;
                if (attempt >= MAX_OPTIMISTIC_ATTEMPTS) {
                    throw new BookingException(HttpStatus.CONFLICT,
                            "Booking changed during a concurrent request; retry the operation");
                }
            }
        }
    }

    private boolean isOptimisticConflict(Throwable failure) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof OptimisticLockException || cause instanceof OptimisticLockingFailureException) {
                return true;
            }
        }
        return false;
    }
}
