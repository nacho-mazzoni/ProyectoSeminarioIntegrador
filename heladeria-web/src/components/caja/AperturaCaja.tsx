"use client";

import { useEffect, useRef, useState } from "react";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Loader2, LockOpen } from "lucide-react";
import { toast } from "sonner";
import { api } from "@/services/api";
import { formatPrice } from "@/lib/cart-utils";
import { guardarUltimoFondo, leerUltimoFondo, parseMonto } from "@/lib/caja-utils";
import { MontoInput } from "@/components/caja/MontoInput";
import { Button } from "@/components/ui/button";
import { Label } from "@/components/ui/label";

/**
 * Opening of the cash register. The cash field starts EMPTY and focused: the last amount is only a
 * shortcut ("Usar $X") that has to be pressed, never assumed. Enter opens the shift.
 */
export function AperturaCaja({ titulo = "Abrí la caja para empezar a vender" }: { titulo?: string }) {
  const queryClient = useQueryClient();
  const [texto, setTexto] = useState("");
  const [ultimo, setUltimo] = useState<number | null>(null);
  const inputRef = useRef<HTMLInputElement>(null);

  useEffect(() => {
    // eslint-disable-next-line react-hooks/set-state-in-effect
    setUltimo(leerUltimoFondo());
    inputRef.current?.focus();
  }, []);

  const monto = parseMonto(texto);
  const abrir = useMutation({
    mutationFn: (fondo: number) => api.caja.abrir(fondo),
    onSuccess: (turno) => {
      guardarUltimoFondo(turno.fondoInicial);
      queryClient.setQueryData(["turno-actual"], turno);
      queryClient.invalidateQueries({ queryKey: ["turno-actual"] });
      queryClient.invalidateQueries({ queryKey: ["tienda-online"] });
      // Opening the till also clocks the person in.
      queryClient.invalidateQueries({ queryKey: ["jornada-actual"] });
      queryClient.invalidateQueries({ queryKey: ["jornadas"] });
      toast.success("Caja abierta. La tienda online ya recibe pedidos");
    },
    onError: (err) => {
      toast.error(err instanceof Error ? err.message : "No se pudo abrir la caja");
      queryClient.invalidateQueries({ queryKey: ["turno-actual"] });
    },
  });

  const enviar = (e: React.FormEvent) => {
    e.preventDefault();
    if (monto !== null && !abrir.isPending) abrir.mutate(monto);
  };

  return (
    <div className="mx-auto flex max-w-md flex-col gap-5 py-10">
      <div className="flex flex-col items-center gap-2 text-center">
        <span className="grid size-12 place-items-center rounded-lg bg-secondary text-primary">
          <LockOpen className="size-6" aria-hidden="true" />
        </span>
        <h2 className="text-title">{titulo}</h2>
        <p className="text-sm text-muted-foreground">Contá el efectivo que hay en la caja e ingresalo. También se abre la tienda online y empieza tu turno.</p>
      </div>
      <form onSubmit={enviar} className="space-y-4 rounded-lg border border-border bg-card p-5">
        <div className="space-y-1.5">
          <Label htmlFor="fondo-inicial">Efectivo en caja</Label>
          <MontoInput id="fondo-inicial" ref={inputRef} grande value={texto} onChange={setTexto} />
        </div>
        {ultimo !== null && (
          <Button type="button" variant="outline" className="w-full" onClick={() => { setTexto(String(ultimo)); inputRef.current?.focus(); }}>
            Usar {formatPrice(ultimo)} <span className="text-xs text-muted-foreground">(la última vez)</span>
          </Button>
        )}
        <Button type="submit" size="lg" className="h-12 w-full text-base" disabled={monto === null || abrir.isPending}>
          {abrir.isPending && <Loader2 className="animate-spin" />}
          Abrir caja
          <kbd className="ml-1 rounded bg-primary-foreground/15 px-1.5 text-xs">Enter</kbd>
        </Button>
      </form>
    </div>
  );
}
