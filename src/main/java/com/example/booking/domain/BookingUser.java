package com.example.booking.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.OffsetDateTime;

@Entity
@Table(name = "booking_users")
public class BookingUser {
    @Id
    @Column(length = 10)
    private String id;

    @Version
    private long version;

    @Column(name = "last_action_at", nullable = false)
    private OffsetDateTime lastActionAt;

    protected BookingUser() {}

    public BookingUser(String id, OffsetDateTime lastActionAt) {
        this.id = id;
        this.lastActionAt = lastActionAt;
    }

    public String getId() { return id; }
    public void touch(OffsetDateTime at) { this.lastActionAt = at; }
}
