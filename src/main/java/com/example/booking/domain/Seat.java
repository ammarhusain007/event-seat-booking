package com.example.booking.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(name = "seat_master", uniqueConstraints = @UniqueConstraint(name = "uk_seat_number", columnNames = "seat_number"))
public class Seat {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "seat_number", nullable = false, length = 30)
    private String seatNumber;

    @Column(name = "section_name", nullable = false, length = 80)
    private String sectionName;

    protected Seat() {}

    public Seat(String seatNumber, String sectionName) {
        this.seatNumber = seatNumber;
        this.sectionName = sectionName;
    }

    public Long getId() { return id; }
    public String getSeatNumber() { return seatNumber; }
    public String getSectionName() { return sectionName; }
}
