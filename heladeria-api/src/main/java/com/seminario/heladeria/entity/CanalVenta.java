package com.seminario.heladeria.entity;

import com.seminario.heladeria.exception.BusinessRuleException;

import java.util.Locale;

/** Where an order was placed: the online shop or the counter (mostrador). */
public enum CanalVenta {
    ONLINE,
    MOSTRADOR;

    /** Parses an optional filter value: null or blank means "all channels". */
    public static CanalVenta parseFiltro(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        try {
            return valueOf(valor.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BusinessRuleException("Canal inválido: " + valor + " (usá ONLINE o MOSTRADOR)");
        }
    }

    /** Name for native queries, null when there is no filter. */
    public static String nombreOrNull(CanalVenta canal) {
        return canal == null ? null : canal.name();
    }
}
