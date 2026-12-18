package com.seminario.heladeria.facturacion;

/**
 * A failure talking to ARCA. {@code incierto} means the request may have reached ARCA (timeout,
 * dropped connection, server error after sending): the receipt must be looked up before retrying.
 */
public class ArcaException extends RuntimeException {

    private final boolean incierto;

    public ArcaException(String message, boolean incierto) {
        super(message);
        this.incierto = incierto;
    }

    public ArcaException(String message, boolean incierto, Throwable cause) {
        super(message, cause);
        this.incierto = incierto;
    }

    public boolean isIncierto() { return incierto; }
}
