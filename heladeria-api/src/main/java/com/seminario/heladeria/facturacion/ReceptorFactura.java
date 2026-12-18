package com.seminario.heladeria.facturacion;

import com.seminario.heladeria.dto.request.ReceptorRequest;
import com.seminario.heladeria.entity.Comprobante;
import com.seminario.heladeria.entity.CondicionIvaReceptor;
import com.seminario.heladeria.exception.BusinessRuleException;
import com.seminario.heladeria.notificacion.cliente.TextosCliente;

import java.math.BigDecimal;
import java.util.Locale;

/** The customer of an invoice, validated: VAT condition, document (ARCA codes) and name. */
public record ReceptorFactura(CondicionIvaReceptor condicion, int docTipo, long docNro, String nombre) {

    public static final ReceptorFactura CONSUMIDOR_FINAL =
            new ReceptorFactura(CondicionIvaReceptor.CONSUMIDOR_FINAL, Comprobante.DOC_SIN_IDENTIFICAR, 0, null);

    /**
     * Validates what the staff typed. Above {@code tope} a consumidor final has to be identified
     * (ARCA's rule; the amount is a setting). Throws {@link BusinessRuleException} with a message
     * for the screen.
     */
    public static ReceptorFactura de(ReceptorRequest r, BigDecimal total, BigDecimal tope) {
        CondicionIvaReceptor condicion = condicion(r == null ? null : r.getCondicionIva());
        String tipo = r == null || r.getDocTipo() == null ? "" : r.getDocTipo().trim().toUpperCase(Locale.ROOT);
        String numero = r == null || r.getDocNumero() == null ? "" : r.getDocNumero().replaceAll("\\D", "");
        String nombre = r == null || r.getNombre() == null || r.getNombre().isBlank() ? null : r.getNombre().trim();

        if (condicion != CondicionIvaReceptor.CONSUMIDOR_FINAL) {
            if (!"CUIT".equals(tipo) || numero.isEmpty()) {
                throw new BusinessRuleException(condicion.getEtiqueta() + ": ingresá el CUIT");
            }
            if (nombre == null) {
                throw new BusinessRuleException("Ingresá la razón social del cliente");
            }
        }
        if (tipo.isEmpty() || numero.isEmpty()) {
            if (tope != null && total.compareTo(tope) >= 0) {
                throw new BusinessRuleException("Desde " + TextosCliente.precio(tope)
                        + " hay que identificar al cliente (DNI o CUIT)");
            }
            return new ReceptorFactura(CondicionIvaReceptor.CONSUMIDOR_FINAL, Comprobante.DOC_SIN_IDENTIFICAR, 0, nombre);
        }
        return switch (tipo) {
            case "CUIT" -> {
                if (!cuitValido(numero)) throw new BusinessRuleException("El CUIT no es válido");
                yield new ReceptorFactura(condicion, Comprobante.DOC_CUIT, Long.parseLong(numero), nombre);
            }
            case "DNI" -> {
                if (numero.length() < 7 || numero.length() > 8) throw new BusinessRuleException("El DNI no es válido");
                yield new ReceptorFactura(condicion, Comprobante.DOC_DNI, Long.parseLong(numero), nombre);
            }
            default -> throw new BusinessRuleException("Tipo de documento inválido");
        };
    }

    private static CondicionIvaReceptor condicion(String valor) {
        if (valor == null || valor.isBlank()) return CondicionIvaReceptor.CONSUMIDOR_FINAL;
        try {
            return CondicionIvaReceptor.valueOf(valor.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new BusinessRuleException("Condición de IVA inválida");
        }
    }

    /** 11 digits and the check digit of ARCA (weights 5,4,3,2,7,6,5,4,3,2). */
    public static boolean cuitValido(String cuit) {
        if (cuit == null || !cuit.matches("\\d{11}")) return false;
        int[] pesos = {5, 4, 3, 2, 7, 6, 5, 4, 3, 2};
        int suma = 0;
        for (int i = 0; i < 10; i++) suma += (cuit.charAt(i) - '0') * pesos[i];
        int verificador = 11 - (suma % 11);
        if (verificador == 11) verificador = 0;
        if (verificador == 10) return false;
        return verificador == cuit.charAt(10) - '0';
    }
}
