"use client";

import { useState } from "react";
import { ArrowRightLeft, Banknote, CreditCard, Loader2, WalletCards, type LucideIcon } from "lucide-react";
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
  onClose: () => void;
  onConfirm: (metodo: MetodoPagoMostrador, montoRecibido?: number) => void;
}

/** Payment method, cash received and change. Enter confirms, Esc goes back to the sale. */
export function CobroDialog({ open, total, procesando, onClose, onConfirm }: CobroDialogProps) {
  return (
    <Dialog open={open} onOpenChange={(o) => !o && !procesando && onClose()}>
      {open && <CobroDialogBody total={total} procesando={procesando} onConfirm={onConfirm} />}
    </Dialog>
  );
}

function CobroDialogBody({ total, procesando, onConfirm }: Pick<CobroDialogProps, "total" | "procesando" | "onConfirm">) {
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
      className="max-w-xl rounded-3xl bg-card"
      onInteractOutside={(e) => procesando && e.preventDefault()}
      onKeyDown={(e) => {
        // Enter always confirms, even with the focus on a payment method button.
        if (e.key === "Enter") {
          e.preventDefault();
          confirmar();
        }
      }}
    >
      <form onSubmit={confirmar} className="space-y-5">
        <DialogHeader>
          <DialogTitle className="font-display text-2xl">Cobrar</DialogTitle>
          <DialogDescription>
            Total a cobrar <span className="font-display text-2xl font-semibold text-foreground">{formatPrice(total)}</span>
          </DialogDescription>
        </DialogHeader>

        <fieldset>
          <legend className="mb-2 text-sm font-semibold">Medio de pago</legend>
          <div className="grid grid-cols-2 gap-2 sm:grid-cols-4">
            {METODOS_MOSTRADOR.map((m) => {
              const Icono = ICONOS[m];
              const activo = metodo === m;
              return (
                <button
                  key={m}
                  type="button"
                  aria-pressed={activo}
                  onClick={() => setMetodo(m)}
                  className={cn(
                    "flex flex-col items-center gap-1.5 rounded-2xl border px-2 py-3 text-sm font-semibold transition-colors",
                    "focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring",
                    activo ? "border-primary bg-primary text-primary-foreground" : "border-border bg-background hover:bg-secondary",
                  )}
                >
                  <Icono className="size-5" aria-hidden="true" />
                  {METODO_PAGO_LABELS[m]}
                </button>
              );
            })}
          </div>
        </fieldset>

        {esEfectivo ? (
          <div className="space-y-3">
            <div className="space-y-2">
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
                className="h-14 rounded-2xl text-2xl font-semibold"
              />
            </div>
            <div className="flex flex-wrap gap-2">
              {montosSugeridos(total).map((monto, i) => (
                <Button
                  key={monto}
                  type="button"
                  variant="outline"
                  className="rounded-full"
                  onClick={() => setRecibidoTexto(String(monto))}
                >
                  {i === 0 ? `Exacto ${formatPrice(monto)}` : formatPrice(monto)}
                </Button>
              ))}
            </div>
            <div
              className={cn(
                "flex items-baseline justify-between rounded-2xl px-4 py-3",
                vuelto === null && recibidoTexto !== "" ? "bg-destructive/10" : "bg-secondary/50",
              )}
              aria-live="polite"
            >
              <span className="text-sm font-semibold">Vuelto</span>
              {vuelto !== null ? (
                <span className="font-display text-3xl font-semibold">{formatPrice(vuelto)}</span>
              ) : (
                <span className="text-sm text-destructive">
                  {recibidoTexto === "" ? "Ingresá el monto recibido" : "El monto no alcanza"}
                </span>
              )}
            </div>
          </div>
        ) : (
          <p className="rounded-2xl bg-secondary/50 px-4 py-3 text-sm">{AYUDA[metodo]}</p>
        )}

        <DialogFooter>
          <Button type="submit" size="lg" className="h-12 w-full rounded-full text-base" disabled={!puedeConfirmar}>
            {procesando && <Loader2 className="animate-spin" />}
            Confirmar cobro
            <kbd className="ml-1 rounded bg-primary-foreground/15 px-1.5 text-xs">Enter</kbd>
          </Button>
        </DialogFooter>
      </form>
    </DialogContent>
  );
}
