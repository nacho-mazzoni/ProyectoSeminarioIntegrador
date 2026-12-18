package com.seminario.heladeria.dto.request;

import jakarta.validation.constraints.Size;

/**
 * Who the invoice is for. Empty = consumidor final without identification. A CUIT is required
 * for a registered business or a monotributista (they get an "A" invoice).
 */
public class ReceptorRequest {

    /** CONSUMIDOR_FINAL (default) | RESPONSABLE_INSCRIPTO | MONOTRIBUTO | EXENTO */
    private String condicionIva;

    /** CUIT | DNI; empty without identification. */
    private String docTipo;

    @Size(max = 20, message = "Número de documento inválido")
    private String docNumero;

    @Size(max = 150, message = "El nombre es demasiado largo")
    private String nombre;

    public String getCondicionIva() { return condicionIva; }
    public void setCondicionIva(String condicionIva) { this.condicionIva = condicionIva; }
    public String getDocTipo() { return docTipo; }
    public void setDocTipo(String docTipo) { this.docTipo = docTipo; }
    public String getDocNumero() { return docNumero; }
    public void setDocNumero(String docNumero) { this.docNumero = docNumero; }
    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }
}
