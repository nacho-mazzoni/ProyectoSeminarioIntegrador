package com.seminario.heladeria.entity;

/**
 * VAT condition of the customer, with ARCA's code (CondicionIVAReceptorId) and the letter of the
 * invoice the shop (responsable inscripto) issues: A needs a CUIT.
 */
public enum CondicionIvaReceptor {
    CONSUMIDOR_FINAL(5, "Consumidor final", TipoComprobante.FACTURA_B),
    RESPONSABLE_INSCRIPTO(1, "IVA Responsable Inscripto", TipoComprobante.FACTURA_A),
    MONOTRIBUTO(6, "Responsable Monotributo", TipoComprobante.FACTURA_A),
    EXENTO(4, "IVA Sujeto Exento", TipoComprobante.FACTURA_B);

    private final int codigo;
    private final String etiqueta;
    private final TipoComprobante factura;

    CondicionIvaReceptor(int codigo, String etiqueta, TipoComprobante factura) {
        this.codigo = codigo;
        this.etiqueta = etiqueta;
        this.factura = factura;
    }

    public int getCodigo() { return codigo; }
    public String getEtiqueta() { return etiqueta; }
    /** Invoice type for this customer. */
    public TipoComprobante factura() { return factura; }

    public static CondicionIvaReceptor deCodigo(int codigo) {
        for (CondicionIvaReceptor c : values()) {
            if (c.codigo == codigo) return c;
        }
        throw new IllegalArgumentException("Condición de IVA desconocida: " + codigo);
    }
}
