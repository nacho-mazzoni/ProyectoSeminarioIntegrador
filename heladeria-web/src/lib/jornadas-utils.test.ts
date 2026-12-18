import { describe, expect, it } from "vitest";
import { formatearMinutos, horasDecimales, jornadasACsv, minutosDesde, resumenPorPersona } from "@/lib/jornadas-utils";
import type { JornadaResponse } from "@/lib/types";

const j = (over: Partial<JornadaResponse>): JornadaResponse => ({
  idJornada: 1, idUsuario: 1, usuario: "ana@rumba.com", rol: "Cajero",
  entrada: "2026-12-14T13:00:00Z", salida: "2026-12-14T21:00:00Z", abierta: false, minutos: 480,
  aRevisar: false, manual: false, editadaPor: null, editadaEn: null, motivoEdicion: null,
  entradaOriginal: null, salidaOriginal: null, ...over,
});

describe("jornadas", () => {
  it("formats durations", () => {
    expect(formatearMinutos(425)).toBe("7 h 05 min");
    expect(formatearMinutos(45)).toBe("45 min");
    expect(horasDecimales(425)).toBe("7,08");
    expect(minutosDesde("2026-12-14T13:00:00Z", new Date("2026-12-14T14:30:59Z"))).toBe(90);
  });

  it("adds up hours per person", () => {
    const r = resumenPorPersona([
      j({ idJornada: 1 }),
      j({ idJornada: 2, entrada: "2026-12-15T13:00:00Z", minutos: 300, aRevisar: true }),
      j({ idJornada: 3, idUsuario: 2, usuario: "beto@rumba.com", minutos: 60, abierta: true, salida: null }),
    ]);
    expect(r).toHaveLength(2);
    expect(r[0]).toMatchObject({ usuario: "ana@rumba.com", minutos: 780, jornadas: 2, dias: 2, aRevisar: 1, abierta: false });
    expect(r[1]).toMatchObject({ usuario: "beto@rumba.com", abierta: true });
  });

  it("exports a CSV Excel opens safely", () => {
    const csv = jornadasACsv([j({ motivoEdicion: '=HYPERLINK("x"); ojo', editadaPor: "admin@rumba.com" })]);
    expect(csv.startsWith("﻿Persona;Fecha;")).toBe(true);
    expect(csv).toContain(";8,00;480;");
    expect(csv).toContain(`"'=HYPERLINK(""x""); ojo"`);
  });
});
