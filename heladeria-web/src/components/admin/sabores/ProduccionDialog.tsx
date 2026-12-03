"use client";

import { useMutation } from "@tanstack/react-query";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { Loader2 } from "lucide-react";
import { toast } from "sonner";
import { ApiError, api } from "@/services/api";
import type { SaborResponse } from "@/lib/types";
import { baldesAGramos, formatBaldes, formatGramos } from "@/lib/stock-utils";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import {
  Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle,
} from "@/components/ui/dialog";

const schema = z.object({
  baldes: z.coerce.number({ invalid_type_error: "Ingresá un número" })
    .min(0.1, "Mínimo 0,1 baldes").max(1000, "Cantidad demasiado grande"),
  motivo: z.string().optional(),
});

type FormData = z.infer<typeof schema>;

export function ProduccionDialog({
  sabor, onOpenChange, onSuccess,
}: {
  sabor: SaborResponse | null;
  onOpenChange: (open: boolean) => void;
  onSuccess: () => void;
}) {
  const form = useForm<FormData>({ resolver: zodResolver(schema), defaultValues: { baldes: 1, motivo: "" } });

  const mutation = useMutation({
    mutationFn: (data: FormData) =>
      api.admin.sabores.cargarProduccion(sabor!.idSabor, { baldes: data.baldes, motivo: data.motivo || undefined }),
    onSuccess: (actualizado) => {
      toast.success(`Producción cargada: ${actualizado.nombre} ahora tiene ${formatBaldes(actualizado.stockGramos, actualizado.gramosPorBalde)}`);
      onSuccess();
      onOpenChange(false);
      form.reset({ baldes: 1, motivo: "" });
    },
    onError: (error) => {
      if (error instanceof ApiError) {
        Object.entries(error.fieldErrors).forEach(([field, message]) => form.setError(field as keyof FormData, { message }));
      }
      toast.error(error instanceof Error ? error.message : "No se pudo cargar la producción");
    },
  });

  // eslint-disable-next-line react-hooks/incompatible-library
  const baldes = Number(form.watch("baldes")) || 0;
  const gramos = sabor ? baldesAGramos(baldes, sabor.gramosPorBalde) : 0;

  return (
    <Dialog open={sabor !== null} onOpenChange={onOpenChange}>
      <DialogContent>
        <DialogHeader>
          <DialogTitle>Cargar producción{sabor ? `: ${sabor.nombre}` : ""}</DialogTitle>
          <DialogDescription>
            Sumá los baldes que salieron de producción. Si el sabor se había agotado, vuelve a estar disponible.
          </DialogDescription>
        </DialogHeader>
        {sabor && (
          <form onSubmit={form.handleSubmit((d) => mutation.mutate(d))} className="space-y-4">
            <div className="space-y-2">
              <Label htmlFor="prod-baldes">Baldes producidos</Label>
              <Input id="prod-baldes" type="number" step="0.1" min="0.1" {...form.register("baldes")} className="h-11" />
              {form.formState.errors.baldes && (
                <p className="text-xs text-destructive">{form.formState.errors.baldes.message}</p>
              )}
              <p className="text-xs text-muted-foreground">
                {baldes > 0 && <>Suma {formatGramos(gramos)}. </>}
                Quedaría en {formatBaldes(sabor.stockGramos + gramos, sabor.gramosPorBalde)}.
              </p>
            </div>
            <div className="space-y-2">
              <Label htmlFor="prod-motivo">Nota (opcional)</Label>
              <Input id="prod-motivo" {...form.register("motivo")} placeholder="Ej: tanda de la mañana" className="h-11" />
            </div>
            <DialogFooter>
              <Button type="submit" className="rounded-full" disabled={mutation.isPending}>
                {mutation.isPending && <Loader2 className="size-4 animate-spin" />}
                Cargar producción
              </Button>
            </DialogFooter>
          </form>
        )}
      </DialogContent>
    </Dialog>
  );
}
