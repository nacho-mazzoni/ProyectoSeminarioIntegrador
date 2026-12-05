"use client";

import { createPortal } from "react-dom";
import { formatPrice } from "@/lib/cart-utils";
import { etiquetaBochas, metodoPagoLabel } from "@/lib/mostrador-utils";
import type { PedidoResponse } from "@/lib/types";

/**
 * Receipt for an 80 mm thermal printer. It is rendered straight into <body> and is only
 * visible when printing: the print rules in globals.css hide everything else on the page.
 */
export function TicketImprimible({ venta }: { venta: PedidoResponse }) {
  // Only rendered after a sale, so always in the browser; guard anyway for SSR.
  if (typeof document === "undefined") return null;

  const fecha = new Date(venta.fecha);

  return createPortal(
    <div className="ticket-80mm" aria-hidden="true">
      {/* Page size only while a receipt is mounted, so other pages print normally. */}
      <style>{"@page { size: 80mm auto; margin: 0; }"}</style>
      <div className="ticket-80mm__center">
        <p className="ticket-80mm__marca">Rumba Habana</p>
        <p>Heladería artesanal</p>
      </div>
      <hr />
      <p>
        {fecha.toLocaleDateString("es-AR")} {fecha.toLocaleTimeString("es-AR", { hour: "2-digit", minute: "2-digit" })}
      </p>
      <p>Ticket: {venta.numeroSeguimiento ?? venta.idPedido}</p>
      {venta.vendedor && <p>Atendió: {venta.vendedor}</p>}
      <hr />
      <table>
        <tbody>
          {venta.detalles.map((d) => (
            <tr key={d.idDetalle}>
              <td>
                {d.cantidad} x {d.producto}
                {d.cantidadBochas ? <span className="ticket-80mm__detalle">{etiquetaBochas(d.cantidadBochas)}</span> : null}
                {d.sabores.length === 0 && d.gustosEstado === "PENDIENTE" && d.maxSabores ? (
                  <span className="ticket-80mm__detalle">hasta {d.maxSabores} {d.maxSabores === 1 ? "gusto" : "gustos"}</span>
                ) : null}
                {d.sabores.length > 0 && <span className="ticket-80mm__detalle">{d.sabores.join(", ")}</span>}
                {d.adicionales.length > 0 && <span className="ticket-80mm__detalle">+ {d.adicionales.join(", ")}</span>}
              </td>
              <td className="ticket-80mm__importe">{formatPrice(d.precioUnitHist * d.cantidad)}</td>
            </tr>
          ))}
        </tbody>
      </table>
      <hr />
      <table>
        <tbody>
          <tr className="ticket-80mm__total">
            <td>TOTAL</td>
            <td className="ticket-80mm__importe">{formatPrice(venta.total)}</td>
          </tr>
          <tr>
            <td>{metodoPagoLabel(venta.metodoPago)}</td>
            <td className="ticket-80mm__importe">{formatPrice(venta.montoRecibido ?? venta.total)}</td>
          </tr>
          {venta.metodoPago === "efectivo" && venta.vuelto != null && (
            <tr>
              <td>Vuelto</td>
              <td className="ticket-80mm__importe">{formatPrice(venta.vuelto)}</td>
            </tr>
          )}
        </tbody>
      </table>
      <hr />
      <div className="ticket-80mm__center">
        <p>¡Gracias por tu visita!</p>
        <p className="ticket-80mm__legal">Comprobante no válido como factura</p>
      </div>
    </div>,
    document.body,
  );
}
