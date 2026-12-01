package com.example.booking.domain;

import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;

import java.math.BigDecimal;

@Entity
@Table(name = "event_seats")
public class EventSeat {
    @EmbeddedId
    private EventSeatId id;

    @MapsId("eventId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_id", nullable = false)
    private Event event;

    @MapsId("seatId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "seat_id", nullable = false)
    private Seat seat;

    private BigDecimal price;

    protected EventSeat() {}

    public EventSeat(Event event, Seat seat, BigDecimal price) {
        this.id = new EventSeatId(event.getId(), seat.getId());
        this.event = event;
        this.seat = seat;
        this.price = price;
    }

    public EventSeatId getId() { return id; }
    public BigDecimal getPrice() { return price; }
}
