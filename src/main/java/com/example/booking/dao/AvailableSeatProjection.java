package com.example.booking.dao;

import java.math.BigDecimal;

public interface AvailableSeatProjection {
    Long getSeatId();
    String getSeatNumber();
    String getSection();
    BigDecimal getPrice();
}
