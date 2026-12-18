import type { JornadaResponse } from "@/lib/types";

/** "7 h 05 min", "45 min". */
export function formatearMinutos(minutos: number): string {
  const m = Math.max(0, Math.round(minutos));
  const h = Math.floor(m / 60);
  const resto = m % 60;
  if (h === 0) return `${resto} min`;
  return `${h} h ${String(resto).padStart(2, "0")} min`;
}

/** Hours with two decimals and a comma, as a spreadsheet in Argentina reads them: "7,08". */
export function horasDecimales(minutos: number): string {
  return (Math.round((minutos / 60) * 100) / 100).toFixed(2).replace(".", ",");
}

/** Minutes between a clock-in and now (for the running counter of an open period). */
export function minutosDesde(entradaIso: string, ahora: Date = new Date()): number {
  return Math.max(0, Math.floor((ahora.getTime() - new Date(entradaIso).getTime()) / 60_000));
}

export interface ResumenPersona {
  idUsuario: number
  usuario: string
  minutos: number
  jornadas: number
  dias: number
  aRevisar: number
  abierta: boolean
}

/** Hours per person in the listed periods (each period counts on the day it started). */
export function resumenPorPersona(jornadas: JornadaResponse[]): ResumenPersona[] {
  const porPersona = new Map<number, ResumenPersona & { diasSet: Set<string> }>();
  for (const j of jornadas) {
    const r = porPersona.get(j.idUsuario) ?? {
      idUsuario: j.idUsuario, usuario: j.usuario, minutos: 0, jornadas: 0, dias: 0, aRevisar: 0, abierta: false, diasSet: new Set<string>(),
    };
    r.minutos += j.minutos;
    r.jornadas += 1;
    r.diasSet.add(new Date(j.entrada).toLocaleDateString("es-AR"));
    if (j.aRevisar) r.aRevisar += 1;
    if (j.abierta) r.abierta = true;
    porPersona.set(j.idUsuario, r);
  }
  return [...porPersona.values()]
    .map(({ diasSet, ...r }) => ({ ...r, dias: diasSet.size }))
    .sort((a, b) => a.usuario.localeCompare(b.usuario));
}

const fechaCsv = (iso: string | null) => (iso ? new Date(iso).toLocaleDateString("es-AR") : "");
const horaCsv = (iso: string | null) => (iso ? new Date(iso).toLocaleTimeString("es-AR", { hour: "2-digit", minute: "2-digit" }) : "");

function celda(valor: string): string {
  // Quotes when needed, and neutralizes formulas (a reason starting with "=" must not run in Excel).
  const seguro = /^[=+\-@]/.test(valor) ? `'${valor}` : valor;
  return /[";\n\r]/.test(seguro) ? `"${seguro.replace(/"/g, '""')}"` : seguro;
}

/** CSV with ";" (Excel in Spanish opens it in columns) and a BOM so accents show right. */
export function jornadasACsv(jornadas: JornadaResponse[]): string {
  const filas = [
    ["Persona", "Fecha", "Entrada", "Salida", "Horas", "Minutos", "A revisar", "Corregida por", "Motivo"],
    ...[...jornadas]
      .sort((a, b) => a.usuario.localeCompare(b.usuario) || a.entrada.localeCompare(b.entrada))
      .map((j) => [
        j.usuario,
        fechaCsv(j.entrada),
        horaCsv(j.entrada),
        j.abierta ? "en curso" : horaCsv(j.salida),
        horasDecimales(j.minutos),
        String(j.minutos),
        j.aRevisar ? "sí" : "",
        j.editadaPor ?? "",
        j.motivoEdicion ?? "",
      ]),
  ];
  return "﻿" + filas.map((f) => f.map(celda).join(";")).join("\r\n");
}

/** `datetime-local` value (local time) of an ISO instant, and back. */
export function aInputLocal(iso: string | null | undefined): string {
  if (!iso) return "";
  const d = new Date(iso);
  const p = (n: number) => String(n).padStart(2, "0");
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}T${p(d.getHours())}:${p(d.getMinutes())}`;
}

export function deInputLocal(valor: string): string | null {
  if (!valor) return null;
  const d = new Date(valor);
  return Number.isNaN(d.getTime()) ? null : d.toISOString();
}
