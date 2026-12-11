package com.krejto.server.exceptions;

public class ImageUploadRateLimitExceeded extends RuntimeException {
    public ImageUploadRateLimitExceeded() {
        super("Image upload limit exceeded. Try again later.");
    }
}
