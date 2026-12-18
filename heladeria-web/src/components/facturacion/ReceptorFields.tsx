"use client";

import { CONDICIONES_IVA } from "@/lib/factura-utils";
import type { CondicionIva, ReceptorRequest } from "@/lib/types";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { cn } from "@/lib/utils";

const SELECT =
  "h-9 w-full rounded-md border border-input bg-background px-2 text-sm focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring";

/**
 * Who the invoice is for. Empty = consumidor final without identification ("B"). A registered
 * business or a monotributista needs CUIT and name, and gets an "A" invoice.
 */
export function ReceptorFields({
  value,
  onChange,
  idPrefix,
  className,
}: {
  value: ReceptorRequest;
  onChange: (v: ReceptorRequest) => void;
  idPrefix: string;
  className?: string;
}) {
  const condicion = value.condicionIva ?? "CONSUMIDOR_FINAL";
  const empresa = condicion !== "CONSUMIDOR_FINAL";
  const docTipo = empresa ? "CUIT" : (value.docTipo ?? "");

  return (
    <div className={cn("grid grid-cols-2 gap-2", className)}>
      <div className="space-y-1">
        <Label htmlFor={`${idPrefix}-condicion`} className="text-xs">Condición de IVA</Label>
        <select
          id={`${idPrefix}-condicion`}
          className={SELECT}
          value={condicion}
          onChange={(e) => {
            const c = e.target.value as CondicionIva;
            onChange({ ...value, condicionIva: c, ...(c !== "CONSUMIDOR_FINAL" ? { docTipo: "CUIT" } : {}) });
          }}
        >
          {CONDICIONES_IVA.map((c) => <option key={c.valor} value={c.valor}>{c.etiqueta}</option>)}
        </select>
      </div>
      <div className="space-y-1">
        <Label htmlFor={`${idPrefix}-doc`} className="text-xs">Documento</Label>
        <div className="flex gap-1">
          <select
            aria-label="Tipo de documento"
            className={cn(SELECT, "w-20 shrink-0")}
            value={docTipo}
            disabled={empresa}
            onChange={(e) => onChange({ ...value, docTipo: (e.target.value || undefined) as ReceptorRequest["docTipo"] })}
          >
            <option value="">—</option>
            <option value="DNI">DNI</option>
            <option value="CUIT">CUIT</option>
          </select>
          <Input
            id={`${idPrefix}-doc`}
            inputMode="numeric"
            className="h-9"
            disabled={!docTipo}
            value={value.docNumero ?? ""}
            onChange={(e) => onChange({ ...value, docTipo: docTipo || undefined, docNumero: e.target.value })}
            placeholder={docTipo === "CUIT" ? "20-12345678-6" : docTipo === "DNI" ? "30123456" : "Sin identificar"}
          />
        </div>
      </div>
      <div className="col-span-2 space-y-1">
        <Label htmlFor={`${idPrefix}-nombre`} className="text-xs">{empresa ? "Razón social" : "Nombre (opcional)"}</Label>
        <Input
          id={`${idPrefix}-nombre`}
          className="h-9"
          maxLength={150}
          value={value.nombre ?? ""}
          onChange={(e) => onChange({ ...value, nombre: e.target.value })}
        />
      </div>
      <p className="col-span-2 text-xs text-muted-foreground">
        {empresa ? "Factura A: hace falta el CUIT y la razón social." : "Factura B. Sin documento sale a consumidor final."}
      </p>
    </div>
  );
}

/** Drops empty fields: an empty customer is sent as nothing (consumidor final). */
export function receptorParaEnviar(r: ReceptorRequest): ReceptorRequest | undefined {
  const limpio: ReceptorRequest = {
    ...(r.condicionIva && r.condicionIva !== "CONSUMIDOR_FINAL" ? { condicionIva: r.condicionIva } : {}),
    ...(r.docTipo && r.docNumero?.trim() ? { docTipo: r.docTipo, docNumero: r.docNumero.trim() } : {}),
    ...(r.nombre?.trim() ? { nombre: r.nombre.trim() } : {}),
  };
  if (r.condicionIva && r.condicionIva !== "CONSUMIDOR_FINAL") limpio.docTipo = "CUIT";
  return Object.keys(limpio).length > 0 ? limpio : undefined;
}
