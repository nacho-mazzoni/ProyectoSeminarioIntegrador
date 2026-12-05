"use client";

import { useState } from "react";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Loader2 } from "lucide-react";
import { toast } from "sonner";
import { api } from "@/services/api";
import { formatPrice } from "@/lib/cart-utils";
import { parseMonto } from "@/lib/caja-utils";
import { MontoInput } from "@/components/caja/MontoInput";
import { Button } from "@/components/ui/button";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";

interface RetiroDialogProps {
  open: boolean;
  /** Cash that is in the drawer now (the most that can be withdrawn). */
  disponible: number;
  onClose: () => void;
}

/** Cash withdrawal during the shift: amount and reason. */
export function RetiroDialog({ open, disponible, onClose }: RetiroDialogProps) {
  return (
    <Dialog open={open} onOpenChange={(o) => !o && onClose()}>
      {open && <Cuerpo disponible={disponible} onClose={onClose} />}
    </Dialog>
  );
}

function Cuerpo({ disponible, onClose }: Pick<RetiroDialogProps, "disponible" | "onClose">) {
  const queryClient = useQueryClient();
  const [texto, setTexto] = useState("");
  const [motivo, setMotivo] = useState("");
  const monto = parseMonto(texto);
  const valido = monto !== null && monto > 0 && monto <= disponible && motivo.trim() !== "";

  const retirar = useMutation({
    mutationFn: () => api.caja.retirar(monto!, motivo.trim()),
    onSuccess: (turno) => {
      queryClient.setQueryData(["turno-actual"], turno);
      toast.success("Retiro registrado");
      onClose();
    },
    onError: (err) => toast.error(err instanceof Error ? err.message : "No se pudo registrar el retiro"),
  });

  return (
    <DialogContent className="max-w-md rounded-xl bg-card">
      <form
        onSubmit={(e) => { e.preventDefault(); if (valido && !retirar.isPending) retirar.mutate(); }}
        className="space-y-4"
      >
        <DialogHeader>
          <DialogTitle>Retiro de efectivo</DialogTitle>
          <DialogDescription>En caja hay {formatPrice(disponible)}.</DialogDescription>
        </DialogHeader>
        <div className="space-y-1.5">
          <Label htmlFor="retiro-monto">Monto</Label>
          <MontoInput id="retiro-monto" autoFocus grande value={texto} onChange={setTexto} />
          {monto !== null && monto > disponible && <p className="text-xs font-medium text-destructive">Es más de lo que hay en caja.</p>}
        </div>
        <div className="space-y-1.5">
          <Label htmlFor="retiro-motivo">Motivo</Label>
          <Input id="retiro-motivo" value={motivo} maxLength={200} onChange={(e) => setMotivo(e.target.value)} placeholder="Ej.: pago a proveedor, resguardo" />
        </div>
        <Button type="submit" size="lg" className="h-12 w-full text-base" disabled={!valido || retirar.isPending}>
          {retirar.isPending && <Loader2 className="animate-spin" />}
          Registrar retiro
        </Button>
      </form>
    </DialogContent>
  );
}
