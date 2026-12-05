package com.example.ingestdynamic.rag.config.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public class FetchException extends ResponseStatusException {
    public FetchException(HttpStatus status, String message) {
        super(status, message);
    }
}
