package com.seminario.heladeria.dto.response;

/** Where the customer sends the money and, by WhatsApp, the receipt. {@code alias} or {@code cbu} may be null, not both. */
public record DatosTransferenciaResponse(String alias, String cbu, String titular, String whatsapp) {}
