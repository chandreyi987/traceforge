package com.traceforge.shared;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.BadCredentialsException;

import java.util.NoSuchElementException;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ApiExceptionHandlerTest {
    private final ApiExceptionHandler handler = new ApiExceptionHandler();

    @Test void mapsUnknownResourcesToNotFound() {
        assertEquals(HttpStatus.NOT_FOUND, handler.notFound(new NoSuchElementException("Missing" )).getStatusCode());
    }

    @Test void mapsInvalidCredentialsToUnauthorized() {
        assertEquals(HttpStatus.UNAUTHORIZED, handler.unauthorized(new BadCredentialsException("Invalid credentials")).getStatusCode());
    }

    @Test void mapsInvalidInputToBadRequestWithStableErrorField() {
        var response = handler.badRequest(new IllegalArgumentException("Invalid threshold"));
        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals("Invalid threshold", response.getBody().get("error"));
    }
}

