"use client";

import { useState } from "react";
import { AlertTriangle, ArrowRightLeft, Banknote, CreditCard, Loader2, WalletCards, type LucideIcon } from "lucide-react";
import { formatPrice } from "@/lib/cart-utils";
import { calcularVuelto, METODO_PAGO_LABELS, METODOS_MOSTRADOR, montosSugeridos } from "@/lib/mostrador-utils";
import type { MetodoPagoMostrador } from "@/lib/types";
import { cn } from "@/lib/utils";
import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";

const ICONOS: Record<MetodoPagoMostrador, LucideIcon> = {
  efectivo: Banknote,
  debito: CreditCard,
  credito: WalletCards,
  transferencia: ArrowRightLeft,
};

const AYUDA: Record<Exclude<MetodoPagoMostrador, "efectivo">, string> = {
  debito: "Cobrá con el posnet y confirmá cuando la operación esté aprobada.",
  credito: "Cobrá con el posnet y confirmá cuando la operación esté aprobada.",
  transferencia: "Verificá que la transferencia se haya acreditado antes de confirmar.",
};

interface CobroDialogProps {
  open: boolean;
  total: number;
  procesando: boolean;
  /** Gustos de ventas anteriores que siguen sin cargarse hace rato: se avisa, no se bloquea. */
  gustosViejos?: number;
  onClose: () => void;
  onConfirm: (metodo: MetodoPagoMostrador, montoRecibido?: number) => void;
}

/** Payment method (F1-F4), cash received and change. Enter confirms, Esc goes back to the sale. */
export function CobroDialog({ open, total, procesando, gustosViejos = 0, onClose, onConfirm }: CobroDialogProps) {
  return (
    <Dialog open={open} onOpenChange={(o) => !o && !procesando && onClose()}>
      {open && <CobroDialogBody total={total} procesando={procesando} gustosViejos={gustosViejos} onConfirm={onConfirm} />}
    </Dialog>
  );
}

function CobroDialogBody({ total, procesando, gustosViejos = 0, onConfirm }: Pick<CobroDialogProps, "total" | "procesando" | "gustosViejos" | "onConfirm">) {
  const [metodo, setMetodo] = useState<MetodoPagoMostrador>("efectivo");
  const [recibidoTexto, setRecibidoTexto] = useState("");

  const recibido = recibidoTexto.trim() === "" ? NaN : Number(recibidoTexto.replace(",", "."));
  const vuelto = calcularVuelto(total, recibido);
  const esEfectivo = metodo === "efectivo";
  const puedeConfirmar = !procesando && (!esEfectivo || vuelto !== null);

  const confirmar = (e?: React.FormEvent) => {
    e?.preventDefault();
    if (!puedeConfirmar) return;
    onConfirm(metodo, esEfectivo ? recibido : undefined);
  };

  return (
    <DialogContent
      className="max-w-xl rounded-xl bg-card"
      onInteractOutside={(e) => procesando && e.preventDefault()}
      onKeyDown={(e) => {
        if (e.key === "Enter") {
          // Enter always confirms, even with the focus on a payment method button.
          e.preventDefault();
          confirmar();
        } else if (/^F[1-4]$/.test(e.key)) {
          e.preventDefault();
          setMetodo(METODOS_MOSTRADOR[Number(e.key.slice(1)) - 1]);
        }
      }}
    >
      <form onSubmit={confirmar} className="space-y-4">
        <DialogHeader>
          <DialogTitle>Cobrar</DialogTitle>
          <DialogDescription className="sr-only">Elegí el medio de pago y confirmá el cobro.</DialogDescription>
          <p className="text-5xl font-semibold tabular-nums text-foreground" aria-label={`Total a cobrar ${formatPrice(total)}`}>
            {formatPrice(total)}
          </p>
        </DialogHeader>

        <fieldset>
          <legend className="sr-only">Medio de pago</legend>
          <div className="grid grid-cols-2 gap-2 sm:grid-cols-4">
            {METODOS_MOSTRADOR.map((m, i) => {
              const Icono = ICONOS[m];
              const activo = metodo === m;
              return (
                <button
                  key={m}
                  type="button"
                  aria-pressed={activo}
                  onClick={() => setMetodo(m)}
                  className={cn(
                    "flex h-20 flex-col items-center justify-center gap-1 rounded-lg border text-sm font-semibold transition-colors",
                    "focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring",
                    activo ? "border-primary bg-primary text-primary-foreground" : "border-border bg-background hover:bg-secondary",
                  )}
                >
                  <Icono className="size-5" aria-hidden="true" />
                  {METODO_PAGO_LABELS[m]}
                  <kbd className={cn("rounded px-1 text-[0.65rem]", activo ? "bg-primary-foreground/15" : "bg-secondary")}>F{i + 1}</kbd>
                </button>
              );
            })}
          </div>
        </fieldset>

        {esEfectivo ? (
          <div className="space-y-3">
            <div className="space-y-1.5">
              <Label htmlFor="monto-recibido">Monto recibido</Label>
              <Input
                id="monto-recibido"
                type="number"
                inputMode="decimal"
                min={0}
                step="0.01"
                autoFocus
                value={recibidoTexto}
                onChange={(e) => setRecibidoTexto(e.target.value)}
                placeholder={total.toFixed(2)}
                className="h-14 text-2xl font-semibold"
              />
            </div>
            <div className="flex flex-wrap gap-2">
              {montosSugeridos(total, 5).map((monto, i) => (
                <Button key={monto} type="button" variant="outline" onClick={() => setRecibidoTexto(String(monto))}>
                  {i === 0 ? `Exacto ${formatPrice(monto)}` : formatPrice(monto)}
                </Button>
              ))}
            </div>
            <div
              className={cn(
                "flex items-baseline justify-between rounded-lg px-4 py-3",
                vuelto === null && recibidoTexto !== "" ? "bg-terracota/10" : "bg-secondary/60",
              )}
              aria-live="polite"
            >
              <span className="text-sm font-semibold">Vuelto</span>
              {vuelto !== null ? (
                <span className="text-4xl font-semibold tabular-nums">{formatPrice(vuelto)}</span>
              ) : (
                <span className="text-sm font-medium text-destructive">
                  {recibidoTexto === "" ? "Ingresá el monto recibido" : "El monto no alcanza"}
                </span>
              )}
            </div>
          </div>
        ) : (
          <p className="rounded-lg bg-secondary/60 px-4 py-3 text-sm">{AYUDA[metodo]}</p>
        )}

        {gustosViejos > 0 && (
          <p className="flex items-center gap-2 rounded-lg bg-dorado/30 px-3 py-2 text-xs">
            <AlertTriangle className="size-4 shrink-0" aria-hidden="true" />
            Hay {gustosViejos} {gustosViejos === 1 ? "venta" : "ventas"} con los gustos sin cargar hace más de media hora.
          </p>
        )}

        <DialogFooter>
          <Button type="submit" size="lg" className="h-14 w-full text-lg" disabled={!puedeConfirmar}>
            {procesando && <Loader2 className="animate-spin" />}
            Confirmar cobro
            <kbd className="ml-1 rounded bg-primary-foreground/15 px-1.5 text-xs">Enter</kbd>
          </Button>
        </DialogFooter>
      </form>
    </DialogContent>
  );
}
