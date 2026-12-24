package com.seminario.heladeria.service;

import com.seminario.heladeria.dto.response.DatosTransferenciaResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * The shop's bank account for web orders paid by transfer (TRANSFERENCIA_* and WHATSAPP_NUMERO_LOCAL).
 * Without an account, or without the WhatsApp that receives the receipts, the store does not offer it.
 */
@Slf4j
@Component
public class DatosTransferencia {

    private final DatosTransferenciaResponse datos;

    public DatosTransferencia(@Value("${app.transferencia.alias:}") String alias,
                              @Value("${app.transferencia.cbu:}") String cbu,
                              @Value("${app.transferencia.titular:}") String titular,
                              @Value("${app.whatsapp.numero-local:}") String numeroLocal) {
        String a = limpio(alias);
        String c = limpio(cbu);
        String w = null;
        try {
            w = TelefonoWhatsapp.normalizar(numeroLocal);
        } catch (IllegalArgumentException e) {
            log.warn("WHATSAPP_NUMERO_LOCAL no es un número válido");
        }
        boolean hayCuenta = a != null || c != null;
        if (hayCuenta && w == null) {
            log.warn("Hay una cuenta para transferencias pero falta WHATSAPP_NUMERO_LOCAL: la web no las ofrece");
        }
        this.datos = hayCuenta && w != null ? new DatosTransferenciaResponse(a, c, limpio(titular), w) : null;
    }

    /** Empty when the store cannot be paid by transfer. */
    public Optional<DatosTransferenciaResponse> datos() {
        return Optional.ofNullable(datos);
    }

    private static String limpio(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }
}
