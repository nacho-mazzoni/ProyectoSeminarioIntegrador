package com.seminario.heladeria.notificacion.telegram;

/**
 * A failed Telegram Bot API call. Messages never contain the bot token.
 *
 * @see #isReintentable()
 */
public class TelegramException extends RuntimeException {

    private final int codigo;
    private final boolean reintentable;
    /** Seconds Telegram asked us to wait (HTTP 429), or 0. */
    private final int esperarSegundos;

    public TelegramException(String mensaje, int codigo, boolean reintentable, int esperarSegundos) {
        super(mensaje);
        this.codigo = codigo;
        this.reintentable = reintentable;
        this.esperarSegundos = esperarSegundos;
    }

    public int getCodigo() { return codigo; }

    /** Network errors, 429 and 5xx are worth retrying; a bad chat id or token is not. */
    public boolean isReintentable() { return reintentable; }

    public int getEsperarSegundos() { return esperarSegundos; }
}
