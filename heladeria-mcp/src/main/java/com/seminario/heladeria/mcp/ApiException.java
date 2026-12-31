package com.seminario.heladeria.mcp;

/** A failure whose message is safe and useful for the agent to read. */
public class ApiException extends RuntimeException {
    public ApiException(String message) {
        super(message);
    }
}
