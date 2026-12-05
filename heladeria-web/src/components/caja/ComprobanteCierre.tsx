"use client";

import { createPortal } from "react-dom";
import { formatPrice } from "@/lib/cart-utils";
import type { TurnoCajaResponse } from "@/lib/types";

function fechaHora(iso: string | null): string {
  if (!iso) return "—";
  const f = new Date(iso);
  return `${f.toLocaleDateString("es-AR")} ${f.toLocaleTimeString("es-AR", { hour: "2-digit", minute: "2-digit" })}`;
}

/** Closing receipt for the 80 mm printer (same print rules as the sale ticket). */
export function ComprobanteCierre({ turno }: { turno: TurnoCajaResponse }) {
  if (typeof document === "undefined") return null;

  const fila = (etiqueta: string, valor: string, fuerte = false) => (
    <tr className={fuerte ? "ticket-80mm__total" : undefined}>
      <td>{etiqueta}</td>
      <td className="ticket-80mm__importe">{valor}</td>
    </tr>
  );

  return createPortal(
    <div className="ticket-80mm" aria-hidden="true">
      <style>{"@page { size: 80mm auto; margin: 0; }"}</style>
      <div className="ticket-80mm__center">
        <p className="ticket-80mm__marca">Rumba Habana</p>
        <p>Cierre de caja #{turno.idTurno}</p>
      </div>
      <hr />
      <p>Apertura: {fechaHora(turno.fechaApertura)}</p>
      <p>Por: {turno.abiertoPor}</p>
      <p>Cierre: {fechaHora(turno.fechaCierre)}</p>
      <p>Por: {turno.cerradoPor ?? "—"}</p>
      <hr />
      <table>
        <tbody>
          {fila("Efectivo inicial", formatPrice(turno.fondoInicial))}
          {fila("Ventas en efectivo", formatPrice(turno.ventasEfectivo))}
          {fila("Retiros", `- ${formatPrice(turno.totalRetiros)}`)}
          {fila("ESPERADO", formatPrice(turno.efectivoEsperado), true)}
          {fila("CONTADO", formatPrice(turno.efectivoContado ?? 0), true)}
          {fila("DIFERENCIA", formatPrice(turno.diferencia ?? 0), true)}
        </tbody>
      </table>
      {turno.retiros.length > 0 && (
        <>
          <hr />
          <p>Retiros</p>
          <table>
            <tbody>{turno.retiros.map((r) => fila(r.motivo, formatPrice(r.monto)))}</tbody>
          </table>
        </>
      )}
      <hr />
      <p>Otros medios (sin arqueo)</p>
      <table>
        <tbody>
          {fila("Débito", formatPrice(turno.ventasDebito))}
          {fila("Crédito", formatPrice(turno.ventasCredito))}
          {fila("Transferencia", formatPrice(turno.ventasTransferencia))}
          {fila(`Total ventas (${turno.cantidadVentas})`, formatPrice(turno.totalVentas), true)}
        </tbody>
      </table>
      {turno.notas && (
        <>
          <hr />
          <p>Notas: {turno.notas}</p>
        </>
      )}
      <div style={{ height: "14mm" }} />
      <p className="ticket-80mm__center">______________________</p>
      <p className="ticket-80mm__center">Firma</p>
    </div>,
    document.body,
  );
}
