package com.example.booking.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.io.Serializable;
import java.util.Objects;

@Embeddable
public class EventSeatId implements Serializable {
    @Column(name = "event_id")
    private Long eventId;

    @Column(name = "seat_id")
    private Long seatId;

    protected EventSeatId() {}

    public EventSeatId(Long eventId, Long seatId) {
        this.eventId = eventId;
        this.seatId = seatId;
    }

    public Long getEventId() { return eventId; }
    public Long getSeatId() { return seatId; }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof EventSeatId that)) return false;
        return Objects.equals(eventId, that.eventId) && Objects.equals(seatId, that.seatId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(eventId, seatId);
    }
}
