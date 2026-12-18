package com.seminario.heladeria.entity;

/**
 * Electronic receipts the shop issues as a VAT-registered business (responsable inscripto):
 * "A" to another registered business or a monotributista (with CUIT), "B" to everyone else.
 * {@code codigo} is ARCA's CbteTipo.
 */
public enum TipoComprobante {
    FACTURA_A(1, "A", "Factura"),
    FACTURA_B(6, "B", "Factura"),
    NOTA_CREDITO_A(3, "A", "Nota de crédito"),
    NOTA_CREDITO_B(8, "B", "Nota de crédito");

    private final int codigo;
    private final String letra;
    private final String nombre;

    TipoComprobante(int codigo, String letra, String nombre) {
        this.codigo = codigo;
        this.letra = letra;
        this.nombre = nombre;
    }

    public int getCodigo() { return codigo; }
    public String getLetra() { return letra; }
    /** "Factura B", "Nota de crédito A". */
    public String etiqueta() { return nombre + " " + letra; }

    public boolean esNotaCredito() {
        return this == NOTA_CREDITO_A || this == NOTA_CREDITO_B;
    }

    /** The credit note that cancels this invoice (same letter). */
    public TipoComprobante notaCredito() {
        return switch (this) {
            case FACTURA_A -> NOTA_CREDITO_A;
            case FACTURA_B -> NOTA_CREDITO_B;
            default -> throw new IllegalStateException("Una nota de crédito no tiene nota de crédito");
        };
    }
}
