package com.dswan.mtg.controller;

import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.server.ResponseStatusException;

@ControllerAdvice(basePackages = "com.dswan.mtg.controller")
public class GlobalClientExceptionHandler {

    @ExceptionHandler(HttpClientErrorException.class)
    public void handleHttpClientError(HttpClientErrorException ex) {
        throw new ResponseStatusException(ex.getStatusCode(), ex.getStatusText(), ex);
    }
}
