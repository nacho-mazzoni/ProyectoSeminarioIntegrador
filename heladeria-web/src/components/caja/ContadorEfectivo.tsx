"use client";

import { useState } from "react";
import { formatPrice } from "@/lib/cart-utils";
import { BILLETES, parseMonto, totalBilletes } from "@/lib/caja-utils";
import { MontoInput } from "@/components/caja/MontoInput";
import { cn } from "@/lib/utils";

interface ContadorEfectivoProps {
  /** Counted cash, or null while nothing valid was typed. */
  onChange: (total: number | null) => void;
}

/** Cash count: a direct amount, or the number of notes of each value (the total adds itself up). */
export function ContadorEfectivo({ onChange }: ContadorEfectivoProps) {
  const [modo, setModo] = useState<"directo" | "billetes">("directo");
  const [directo, setDirecto] = useState("");
  const [cantidades, setCantidades] = useState<Record<number, string>>({});
  const [otros, setOtros] = useState("");

  const calcularBilletes = (c: Record<number, string>, resto: string): number | null => {
    const numeros: Record<number, number> = {};
    let hayAlgo = false;
    for (const b of BILLETES) {
      const n = Number(c[b] ?? "");
      if (c[b] !== undefined && c[b] !== "") hayAlgo = true;
      numeros[b] = Number.isFinite(n) ? n : 0;
    }
    const extra = parseMonto(resto);
    if (extra !== null && extra > 0) hayAlgo = true;
    return hayAlgo ? totalBilletes(numeros) + (extra ?? 0) : null;
  };

  const totalBilletesActual = calcularBilletes(cantidades, otros);

  return (
    <div className="space-y-3">
      <div className="inline-flex rounded-md border border-border p-0.5" role="tablist" aria-label="Forma de contar">
        {(["directo", "billetes"] as const).map((m) => (
          <button
            key={m}
            type="button"
            role="tab"
            aria-selected={modo === m}
            onClick={() => {
              setModo(m);
              onChange(m === "directo" ? parseMonto(directo) : calcularBilletes(cantidades, otros));
            }}
            className={cn(
              "rounded px-3 py-1 text-sm font-medium transition-colors",
              modo === m ? "bg-primary text-primary-foreground" : "text-muted-foreground hover:text-foreground",
            )}
          >
            {m === "directo" ? "Importe directo" : "Por billete"}
          </button>
        ))}
      </div>

      {modo === "directo" ? (
        <MontoInput
          grande
          autoFocus
          aria-label="Efectivo contado"
          value={directo}
          onChange={(v) => { setDirecto(v); onChange(parseMonto(v)); }}
        />
      ) : (
        <div className="space-y-1.5">
          {BILLETES.map((b) => (
            <label key={b} className="flex items-center justify-between gap-3 text-sm">
              <span className="w-20 font-medium tabular-nums">{formatPrice(b)}</span>
              <input
                type="number"
                inputMode="numeric"
                min={0}
                step={1}
                aria-label={`Billetes de ${b}`}
                value={cantidades[b] ?? ""}
                placeholder="0"
                onChange={(e) => {
                  const next = { ...cantidades, [b]: e.target.value };
                  setCantidades(next);
                  onChange(calcularBilletes(next, otros));
                }}
                className="h-9 w-20 rounded-md border border-border bg-background px-2 text-right tabular-nums outline-none focus-visible:ring-2 focus-visible:ring-ring"
              />
              <span className="w-28 text-right tabular-nums text-muted-foreground">
                {formatPrice(b * (Number.isInteger(Number(cantidades[b])) && Number(cantidades[b]) > 0 ? Number(cantidades[b]) : 0))}
              </span>
            </label>
          ))}
          <label className="flex items-center justify-between gap-3 text-sm">
            <span className="font-medium">Monedas y otros</span>
            <MontoInput
              className="h-9 w-32 text-right"
              aria-label="Monedas y otros"
              value={otros}
              onChange={(v) => { setOtros(v); onChange(calcularBilletes(cantidades, v)); }}
            />
          </label>
          <p className="flex justify-between border-t border-border pt-2 text-sm font-semibold">
            <span>Total contado</span>
            <span className="tabular-nums">{formatPrice(totalBilletesActual ?? 0)}</span>
          </p>
        </div>
      )}
    </div>
  );
}
