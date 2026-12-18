"use client";

import { formatPrice } from "@/lib/cart-utils";
import { codigoComprobante, documentoReceptor, formatearCuit, sinIva } from "@/lib/factura-utils";
import type { ComprobanteResponse, PedidoResponse } from "@/lib/types";
import { cn } from "@/lib/utils";

const fecha = (iso: string | null) => (iso ? new Date(`${iso}T12:00:00`).toLocaleDateString("es-AR") : "—");

/**
 * The body of an electronic receipt: shop fiscal data, letter and number, customer, lines,
 * amounts (VAT included for "B" with the "IVA contenido" line, split for "A"), CAE and ARCA's QR.
 * Used inside the 80 mm print (`ticket-80mm` classes) and on the customer's A4 page.
 */
export function FacturaDocumento({
  comprobante: c,
  pedido,
  qrDataUrl,
  formato,
}: {
  comprobante: ComprobanteResponse;
  pedido: PedidoResponse;
  qrDataUrl: string | null;
  formato: "ticket" | "a4";
}) {
  const esA = c.letra === "A";
  const a4 = formato === "a4";
  const caja = a4 ? "rounded-lg border border-border p-4" : "";

  return (
    <div className={cn(a4 && "space-y-4 text-sm")}>
      {c.ambiente === "HOMOLOGACION" && (
        <p className={cn(a4 ? "rounded-md bg-dorado/40 px-3 py-2 text-center text-xs font-semibold" : "ticket-80mm__center")}>
          COMPROBANTE DE PRUEBA — SIN VALIDEZ FISCAL
        </p>
      )}

      <div className={cn(a4 ? "grid grid-cols-[1fr_auto_1fr] gap-4" : "ticket-80mm__center", caja)}>
        <div className={cn(a4 && "space-y-0.5")}>
          <p className={cn(a4 ? "text-base font-semibold" : "ticket-80mm__marca")}>{c.emisor.razonSocial || "Rumba Habana"}</p>
          <p>CUIT {formatearCuit(c.emisor.cuit)}</p>
          {c.emisor.domicilio && <p>{c.emisor.domicilio}</p>}
          <p>{c.emisor.condicionIva}</p>
          {c.emisor.ingresosBrutos && <p>IIBB: {c.emisor.ingresosBrutos}</p>}
          {c.emisor.inicioActividades && <p>Inicio de actividades: {c.emisor.inicioActividades}</p>}
        </div>
        {a4 ? (
          <div className="grid size-16 place-items-center self-start rounded-md border-2 border-foreground text-center">
            <span className="text-3xl font-bold leading-none">{c.letra}</span>
            <span className="text-[0.6rem]">Cód. {codigoComprobante(c.codigo)}</span>
          </div>
        ) : (
          <>
            <hr />
            <p className="ticket-80mm__marca">{c.etiqueta.toUpperCase()}</p>
            <p>Cód. {codigoComprobante(c.codigo)}</p>
          </>
        )}
        <div className={cn(a4 && "space-y-0.5 text-right")}>
          {a4 && <p className="text-base font-semibold">{c.etiqueta}</p>}
          <p>Nº {c.numeroFormateado}</p>
          <p>Fecha: {fecha(c.fecha)}</p>
          {c.asociado && <p>Anula: {c.asociado}</p>}
        </div>
      </div>
      {!a4 && <hr />}

      <div className={caja}>
        <p>{c.receptorNombre ?? (c.docTipo === 99 ? "Consumidor final" : "")}</p>
        {documentoReceptor(c) && <p>{documentoReceptor(c)}</p>}
        <p>Condición frente al IVA: {c.condicionIvaReceptor}</p>
      </div>
      {!a4 && <hr />}

      <table className={cn(a4 && "w-full text-left")}>
        {a4 && (
          <thead>
            <tr className="border-b border-border text-xs text-muted-foreground">
              <th className="py-1 font-medium">Cant.</th>
              <th className="py-1 font-medium">Producto</th>
              <th className="py-1 text-right font-medium">{esA ? "Importe neto" : "Importe"}</th>
            </tr>
          </thead>
        )}
        <tbody>
          {pedido.detalles.map((d) => {
            const importe = d.precioUnitHist * d.cantidad;
            return (
              <tr key={d.idDetalle} className={cn(a4 && "border-b border-border/60")}>
                {a4 && <td className="py-1 tabular-nums">{d.cantidad}</td>}
                <td className={cn(a4 && "py-1")}>{a4 ? d.producto : `${d.cantidad} x ${d.producto}`}</td>
                <td className={cn(a4 ? "py-1 text-right tabular-nums" : "ticket-80mm__importe")}>
                  {formatPrice(esA ? sinIva(importe) : importe)}
                </td>
              </tr>
            );
          })}
        </tbody>
      </table>
      {!a4 && <hr />}

      <table className={cn(a4 && "ml-auto w-64")}>
        <tbody>
          {esA && (
            <>
              <tr>
                <td>Neto gravado</td>
                <td className={cn(a4 ? "text-right tabular-nums" : "ticket-80mm__importe")}>{formatPrice(c.neto)}</td>
              </tr>
              <tr>
                <td>IVA 21%</td>
                <td className={cn(a4 ? "text-right tabular-nums" : "ticket-80mm__importe")}>{formatPrice(c.iva)}</td>
              </tr>
            </>
          )}
          <tr className={cn(a4 ? "text-base font-semibold" : "ticket-80mm__total")}>
            <td>TOTAL</td>
            <td className={cn(a4 ? "text-right tabular-nums" : "ticket-80mm__importe")}>{formatPrice(c.total)}</td>
          </tr>
        </tbody>
      </table>
      {!esA && (
        <p className={cn(a4 ? "text-xs text-muted-foreground" : "ticket-80mm__detalle")}>
          Régimen de Transparencia Fiscal al Consumidor (Ley 27.743): IVA contenido {formatPrice(c.iva)}
        </p>
      )}
      {!a4 && <hr />}

      <div className={cn(a4 ? "flex items-center gap-4 rounded-lg border border-border p-4" : "ticket-80mm__center")}>
        {qrDataUrl && (
          // eslint-disable-next-line @next/next/no-img-element
          <img src={qrDataUrl} alt="Código QR de ARCA" width={a4 ? 112 : 120} height={a4 ? 112 : 120} className={cn(!a4 && "mx-auto")} />
        )}
        <div>
          <p>CAE Nº {c.cae}</p>
          <p>Vto. CAE: {fecha(c.caeVencimiento)}</p>
          <p className={cn(a4 ? "text-xs text-muted-foreground" : "ticket-80mm__detalle")}>Comprobante autorizado por ARCA</p>
        </div>
      </div>
    </div>
  );
}
