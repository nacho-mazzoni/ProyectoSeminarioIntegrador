"use client";

import { useState } from "react";
import { useMutation } from "@tanstack/react-query";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { Loader2 } from "lucide-react";
import { toast } from "sonner";
import { ApiError, api } from "@/services/api";
import type { SaborResponse } from "@/lib/types";
import { baldesAGramos, formatBaldes, formatGramos } from "@/lib/stock-utils";
import { cn } from "@/lib/utils";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Textarea } from "@/components/ui/textarea";
import {
  Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle,
} from "@/components/ui/dialog";

type Tipo = "AJUSTE" | "MERMA";
type Sentido = "SUMAR" | "RESTAR";
type Unidad = "baldes" | "gramos";

const schema = z.object({
  cantidad: z.coerce.number({ invalid_type_error: "Ingresá un número" }).positive("Debe ser mayor a cero"),
  motivo: z.string().trim().min(1, "El motivo es obligatorio"),
});

type FormData = z.infer<typeof schema>;

function Opciones<T extends string>({
  valor, opciones, onChange, etiqueta,
}: {
  valor: T;
  opciones: { valor: T; texto: string }[];
  onChange: (v: T) => void;
  etiqueta: string;
}) {
  return (
    <div role="radiogroup" aria-label={etiqueta} className="grid auto-cols-fr grid-flow-col gap-2">
      {opciones.map((o) => (
        <button
          key={o.valor}
          type="button"
          role="radio"
          aria-checked={valor === o.valor}
          onClick={() => onChange(o.valor)}
          className={cn(
            "h-10 rounded-xl border px-3 text-sm font-medium transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring",
            valor === o.valor ? "border-primary bg-primary text-primary-foreground" : "border-border bg-background hover:bg-secondary",
          )}
        >
          {o.texto}
        </button>
      ))}
    </div>
  );
}

export function AjusteDialog({
  sabor, onOpenChange, onSuccess,
}: {
  sabor: SaborResponse | null;
  onOpenChange: (open: boolean) => void;
  onSuccess: () => void;
}) {
  const [tipo, setTipo] = useState<Tipo>("MERMA");
  const [sentido, setSentido] = useState<Sentido>("RESTAR");
  const [unidad, setUnidad] = useState<Unidad>("baldes");
  const form = useForm<FormData>({ resolver: zodResolver(schema), defaultValues: { cantidad: 1, motivo: "" } });

  const resta = tipo === "MERMA" || sentido === "RESTAR";

  const gramosDe = (cantidad: number) =>
    unidad === "baldes" ? baldesAGramos(cantidad, sabor!.gramosPorBalde) : Math.round(cantidad);

  const mutation = useMutation({
    mutationFn: (data: FormData) => {
      const gramos = gramosDe(data.cantidad);
      return api.admin.sabores.registrarAjuste(sabor!.idSabor, {
        tipo,
        gramos: tipo === "AJUSTE" && sentido === "RESTAR" ? -gramos : gramos,
        motivo: data.motivo.trim(),
      });
    },
    onSuccess: (actualizado) => {
      toast.success(`${tipo === "MERMA" ? "Merma" : "Ajuste"} registrado: ${actualizado.nombre} queda en ${formatBaldes(actualizado.stockGramos, actualizado.gramosPorBalde)}`);
      onSuccess();
      onOpenChange(false);
      form.reset({ cantidad: 1, motivo: "" });
    },
    onError: (error) => {
      if (error instanceof ApiError) {
        Object.entries(error.fieldErrors).forEach(([field, message]) => form.setError(field as keyof FormData, { message }));
      }
      toast.error(error instanceof Error ? error.message : "No se pudo registrar el movimiento");
    },
  });

  // eslint-disable-next-line react-hooks/incompatible-library
  const cantidad = Number(form.watch("cantidad")) || 0;
  const gramos = sabor && cantidad > 0 ? gramosDe(cantidad) : 0;
  const resultado = sabor ? sabor.stockGramos + (resta ? -gramos : gramos) : 0;

  return (
    <Dialog open={sabor !== null} onOpenChange={onOpenChange}>
      <DialogContent>
        <DialogHeader>
          <DialogTitle>Ajuste o merma{sabor ? `: ${sabor.nombre}` : ""}</DialogTitle>
          <DialogDescription>
            Corregí el stock tras un conteo (ajuste) o registrá helado perdido (merma). El motivo es obligatorio.
          </DialogDescription>
        </DialogHeader>
        {sabor && (
          <form onSubmit={form.handleSubmit((d) => mutation.mutate(d))} className="space-y-4">
            <Opciones<Tipo>
              etiqueta="Tipo de movimiento"
              valor={tipo}
              onChange={setTipo}
              opciones={[{ valor: "MERMA", texto: "Merma" }, { valor: "AJUSTE", texto: "Ajuste" }]}
            />
            {tipo === "AJUSTE" && (
              <Opciones<Sentido>
                etiqueta="Sentido del ajuste"
                valor={sentido}
                onChange={setSentido}
                opciones={[{ valor: "SUMAR", texto: "Sumar" }, { valor: "RESTAR", texto: "Restar" }]}
              />
            )}
            <div className="grid grid-cols-[1fr_auto] items-end gap-3">
              <div className="space-y-2">
                <Label htmlFor="ajuste-cantidad">Cantidad</Label>
                <Input id="ajuste-cantidad" type="number" step={unidad === "baldes" ? "0.1" : "1"} min="0" {...form.register("cantidad")} className="h-11" />
              </div>
              <Opciones<Unidad>
                etiqueta="Unidad"
                valor={unidad}
                onChange={setUnidad}
                opciones={[{ valor: "baldes", texto: "Baldes" }, { valor: "gramos", texto: "Gramos" }]}
              />
            </div>
            {form.formState.errors.cantidad && (
              <p className="-mt-2 text-xs text-destructive">{form.formState.errors.cantidad.message}</p>
            )}
            <p className={cn("text-xs", resultado < 0 ? "text-destructive" : "text-muted-foreground")}>
              {resta ? "Resta" : "Suma"} {formatGramos(gramos)}.{" "}
              {resultado < 0
                ? `No alcanza: hay ${formatBaldes(sabor.stockGramos, sabor.gramosPorBalde)}.`
                : `Quedaría en ${formatBaldes(resultado, sabor.gramosPorBalde)}.`}
            </p>
            <div className="space-y-2">
              <Label htmlFor="ajuste-motivo">Motivo</Label>
              <Textarea id="ajuste-motivo" rows={2} {...form.register("motivo")} placeholder="Ej: balde derramado, conteo de cierre…" />
              {form.formState.errors.motivo && (
                <p className="text-xs text-destructive">{form.formState.errors.motivo.message}</p>
              )}
            </div>
            <DialogFooter>
              <Button type="submit" className="rounded-full" disabled={mutation.isPending || resultado < 0}>
                {mutation.isPending && <Loader2 className="size-4 animate-spin" />}
                {tipo === "MERMA" ? "Registrar merma" : "Registrar ajuste"}
              </Button>
            </DialogFooter>
          </form>
        )}
      </DialogContent>
    </Dialog>
  );
}
