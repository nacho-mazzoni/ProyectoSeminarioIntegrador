package com.seminario.heladeria.dto.response;

/** Whether ARCA is set up, for the back office: environment, point of sale and what is missing. */
public record FacturacionEstadoResponse(boolean configurado, String faltante, String ambiente, int puntoVenta,
                                        long porResolver) {}
