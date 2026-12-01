package com.example.booking.controller;

import com.example.booking.service.*;
import com.example.booking.dto.*;

import com.example.booking.dto.ApiModels.ErrorResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;

@RestControllerAdvice
public class ApiExceptionHandler {
    @ExceptionHandler(BookingException.class)
    ResponseEntity<ErrorResponse> booking(BookingException ex) {
        return ResponseEntity.status(ex.status()).body(new ErrorResponse(ex.status().getReasonPhrase(), ex.getMessage()));
    }

    @ExceptionHandler({MissingRequestHeaderException.class, HandlerMethodValidationException.class})
    ResponseEntity<ErrorResponse> badRequest(Exception ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(new ErrorResponse("Bad Request", "A valid X-User-Id header is required"));
    }
}
