package com.example.booking.domain;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinColumns;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.OffsetDateTime;

@Entity
@Table(name = "seat_holds")
public class SeatHold {
    @EmbeddedId
    private EventSeatId id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumns(value = {
            @JoinColumn(name = "event_id", referencedColumnName = "event_id", insertable = false, updatable = false),
            @JoinColumn(name = "seat_id", referencedColumnName = "seat_id", insertable = false, updatable = false)
    }, foreignKey = @ForeignKey(name = "fk_hold_event_seat"))
    private EventSeat eventSeat;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private BookingStatus status;

    @Column(name = "user_id", length = 10)
    private String userId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", referencedColumnName = "id", insertable = false, updatable = false,
            foreignKey = @ForeignKey(name = "fk_hold_user"))
    private BookingUser user;

    @Column(name = "held_until")
    private OffsetDateTime heldUntil;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @Version
    private long version;

    protected SeatHold() {}

    public SeatHold(EventSeatId id, BookingStatus status, OffsetDateTime updatedAt) {
        this.id = id;
        this.status = status;
        this.updatedAt = updatedAt;
    }

    public EventSeatId getId() { return id; }
    public BookingStatus getStatus() { return status; }
    public String getUserId() { return userId; }
    public OffsetDateTime getHeldUntil() { return heldUntil; }
    public void hold(String userId, OffsetDateTime until, OffsetDateTime now) {
        this.status = BookingStatus.HELD;
        this.userId = userId;
        this.heldUntil = until;
        this.updatedAt = now;
    }
    public void confirm(OffsetDateTime now) {
        this.status = BookingStatus.CONFIRMED;
        this.heldUntil = null;
        this.updatedAt = now;
    }
    public void release(OffsetDateTime now) {
        this.status = BookingStatus.AVAILABLE;
        this.userId = null;
        this.heldUntil = null;
        this.updatedAt = now;
    }
}
