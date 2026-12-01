package com.example.booking.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;

@Entity
@Table(name = "events")
public class Event {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String name;

    @Column(name = "opens_at", nullable = false)
    private OffsetDateTime opensAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EventStatus status;

    protected Event() {}

    public Event(String name, OffsetDateTime opensAt, EventStatus status) {
        this.name = name;
        this.opensAt = opensAt;
        this.status = status;
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public OffsetDateTime getOpensAt() { return opensAt; }
    public EventStatus getStatus() { return status; }
}
