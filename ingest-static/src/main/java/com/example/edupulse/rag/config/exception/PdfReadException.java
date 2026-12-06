package com.example.edupulse.rag.config.exception;

public class PdfReadException extends RuntimeException {
    public PdfReadException(String message, Throwable cause) {
        super(message, cause);
    }
}