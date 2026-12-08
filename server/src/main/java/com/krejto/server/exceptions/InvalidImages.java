package com.krejto.server.exceptions;

public class InvalidImages extends RuntimeException {
    public final String message;
    public InvalidImages(String message) {
        this.message = message;
        super(message);
    }
}
