"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useMemo, useState } from "react";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { AlertTriangle, Droplets, History, Loader2, PackagePlus, Pencil, Plus, Scale, Trash2 } from "lucide-react";
import { toast } from "sonner";
import { useAuth } from "@/context/auth-context";
import { ApiError, api } from "@/services/api";
import type { SaborResponse } from "@/lib/types";
import { baldesAGramos, formatBaldes, formatGramos, gramosABaldes } from "@/lib/stock-utils";
import { cn } from "@/lib/utils";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Switch } from "@/components/ui/switch";
import {
  Table, TableBody, TableCell, TableHead, TableHeader, TableRow,
} from "@/components/ui/table";
import { Skeleton } from "@/components/ui/skeleton";
import { EmptyState } from "@/components/shared/EmptyState";
import { ProduccionDialog } from "@/components/admin/sabores/ProduccionDialog";
import { AjusteDialog } from "@/components/admin/sabores/AjusteDialog";
import { HistorialDialog } from "@/components/admin/sabores/HistorialDialog";
import {
  Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle,
} from "@/components/ui/dialog";
import {
  AlertDialog, AlertDialogAction, AlertDialogCancel, AlertDialogContent, AlertDialogDescription,
  AlertDialogFooter, AlertDialogHeader, AlertDialogTitle, AlertDialogTrigger,
} from "@/components/ui/alert-dialog";

const schema = z.object({
  nombre: z.string().min(1, "El nombre es requerido"),
  gramosPorBalde: z.coerce.number().int("Debe ser un número entero").positive("Debe ser un valor positivo"),
  minimoBaldes: z.coerce.number().nonnegative("No puede ser negativo"),
  disponible: z.boolean(),
});

type FormData = z.infer<typeof schema>;

/** Nombre, tamaño del balde y stock mínimo. El stock en sí solo cambia con producción, ajustes y ventas. */
function SaborFormDialog({
  open, onOpenChange, sabor, onSuccess,
}: {
  open: boolean;
  onOpenChange: (v: boolean) => void;
  sabor?: SaborResponse;
  onSuccess: () => void;
}) {
  const form = useForm<FormData>({
    resolver: zodResolver(schema),
    defaultValues: sabor ? {
      nombre: sabor.nombre,
      gramosPorBalde: sabor.gramosPorBalde,
      minimoBaldes: Number(gramosABaldes(sabor.stockMinimoGramos, sabor.gramosPorBalde).toFixed(2)),
      disponible: sabor.disponible,
    } : {
      nombre: "", gramosPorBalde: 5000, minimoBaldes: 0, disponible: true,
    },
  });

  const mutation = useMutation({
    mutationFn: (data: FormData) => {
      const body = {
        nombre: data.nombre,
        gramosPorBalde: data.gramosPorBalde,
        stockMinimoGramos: baldesAGramos(data.minimoBaldes, data.gramosPorBalde),
        disponible: data.disponible,
      };
      return sabor ? api.admin.sabores.actualizar(sabor.idSabor, body) : api.admin.sabores.crear(body);
    },
    onSuccess: () => { toast.success(sabor ? "Sabor actualizado" : "Sabor creado"); onSuccess(); onOpenChange(false); },
    onError: (error) => {
      if (error instanceof ApiError) {
        Object.entries(error.fieldErrors).forEach(([field, message]) => form.setError(field as keyof FormData, { message }));
      }
      toast.error(error instanceof Error ? error.message : "No se pudo guardar");
    },
  });

  // eslint-disable-next-line react-hooks/incompatible-library
  const disponible = form.watch("disponible");
  const sinStock = !sabor || sabor.stockGramos <= 0;

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent>
        <DialogHeader>
          <DialogTitle>{sabor ? "Editar sabor" : "Nuevo sabor"}</DialogTitle>
          <DialogDescription>
            {sabor
              ? "Modificá los datos del sabor. Para cambiar el stock usá “Cargar producción” o “Ajuste o merma”."
              : "El sabor nace sin stock: cargá producción para habilitarlo."}
          </DialogDescription>
        </DialogHeader>
        <form onSubmit={form.handleSubmit((d) => mutation.mutate(d))} className="space-y-4">
          <div className="space-y-2">
            <Label htmlFor="sabor-nombre">Nombre</Label>
            <Input id="sabor-nombre" {...form.register("nombre")} className="h-11" />
            {form.formState.errors.nombre && (
              <p className="text-xs text-destructive">{form.formState.errors.nombre.message}</p>
            )}
          </div>
          <div className="grid grid-cols-2 gap-4">
            <div className="space-y-2">
              <Label htmlFor="sabor-gramos-balde">Gramos por balde</Label>
              <Input id="sabor-gramos-balde" type="number" min="1" step="1" {...form.register("gramosPorBalde")} className="h-11" />
              {form.formState.errors.gramosPorBalde && (
                <p className="text-xs text-destructive">{form.formState.errors.gramosPorBalde.message}</p>
              )}
            </div>
            <div className="space-y-2">
              <Label htmlFor="sabor-minimo">Stock mínimo (baldes)</Label>
              <Input id="sabor-minimo" type="number" min="0" step="0.1" {...form.register("minimoBaldes")} className="h-11" />
              {form.formState.errors.minimoBaldes && (
                <p className="text-xs text-destructive">{form.formState.errors.minimoBaldes.message}</p>
              )}
            </div>
          </div>
          <p className="-mt-2 text-xs text-muted-foreground">
            Por debajo del mínimo aparece una alerta en el panel. Con 0 no se alerta.
          </p>
          {sabor && (
            <div className="space-y-1">
              <div className="flex items-center gap-3">
                <Switch
                  id="sabor-disponible"
                  checked={disponible}
                  disabled={!disponible && sinStock}
                  onCheckedChange={(v) => form.setValue("disponible", v)}
                />
                <Label htmlFor="sabor-disponible">Disponible</Label>
              </div>
              <p className="text-xs text-muted-foreground">
                {!disponible && sinStock
                  ? "Sin stock: se habilita solo al cargar producción."
                  : "Un sabor apagado a mano no se reactiva solo al cargar producción."}
              </p>
            </div>
          )}
          <DialogFooter>
            <Button type="submit" className="rounded-full" disabled={mutation.isPending}>
              {mutation.isPending && <Loader2 className="size-4 animate-spin" />}
              {sabor ? "Guardar cambios" : "Crear sabor"}
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  );
}

/** Barra de nivel: el 100 % es el mayor stock (o mínimo) entre todos los sabores; la marca indica el mínimo. */
function NivelStock({ sabor, escala }: { sabor: SaborResponse; escala: number }) {
  const pct = Math.min(100, (sabor.stockGramos / escala) * 100);
  const minimoPct = sabor.stockMinimoGramos > 0 ? Math.min(100, (sabor.stockMinimoGramos / escala) * 100) : null;
  return (
    <div
      role="meter"
      aria-label={`Stock de ${sabor.nombre}`}
      aria-valuemin={0}
      aria-valuemax={escala}
      aria-valuenow={sabor.stockGramos}
      aria-valuetext={formatBaldes(sabor.stockGramos, sabor.gramosPorBalde)}
      className="relative h-2.5 w-full min-w-28 rounded-full bg-secondary"
    >
      <div
        className={cn("h-full rounded-full transition-all", sabor.bajoMinimo ? "bg-destructive" : "bg-primary")}
        style={{ width: `${pct}%` }}
      />
      {minimoPct !== null && (
        <span
          title={`Mínimo: ${formatBaldes(sabor.stockMinimoGramos, sabor.gramosPorBalde)}`}
          className="absolute -top-0.5 h-3.5 w-0.5 rounded bg-foreground/50"
          style={{ left: `${minimoPct}%` }}
        />
      )}
    </div>
  );
}

function EstadoSabor({ sabor }: { sabor: SaborResponse }) {
  if (sabor.disponible) {
    return (
      <>
        <span className="inline-block size-2.5 rounded-full bg-success" />
        <span className="ml-1.5 text-sm">Disponible</span>
      </>
    );
  }
  return (
    <>
      <span className="inline-block size-2.5 rounded-full bg-destructive" />
      <span className="ml-1.5 text-sm">{sabor.agotadoAuto ? "Agotado" : "No disponible"}</span>
    </>
  );
}

export default function AdminSaboresPage() {
  const qc = useQueryClient();
  const [dialogOpen, setDialogOpen] = useState(false);
  const [editing, setEditing] = useState<SaborResponse | undefined>(undefined);
  const [produccion, setProduccion] = useState<SaborResponse | null>(null);
  const [ajuste, setAjuste] = useState<SaborResponse | null>(null);
  const [historial, setHistorial] = useState<SaborResponse | null>(null);
  // Cada apertura monta el formulario de cero (valores iniciales y errores limpios)
  const [aperturas, setAperturas] = useState(0);
  const { isReady, isAuthenticated } = useAuth();

  const { data: sabores = [], isLoading } = useQuery({
    queryKey: ["admin-sabores"],
    queryFn: api.admin.sabores.listar,
    enabled: isReady && isAuthenticated,
  });

  const escala = useMemo(
    () => Math.max(1, ...sabores.flatMap((s) => [s.stockGramos, s.stockMinimoGramos])),
    [sabores],
  );
  const bajoMinimo = sabores.filter((s) => s.bajoMinimo);

  const refrescar = () => {
    qc.invalidateQueries({ queryKey: ["admin-sabores"] });
    qc.invalidateQueries({ queryKey: ["admin-sabor-movimientos"] });
    qc.invalidateQueries({ queryKey: ["admin-dashboard-stats"] });
    qc.invalidateQueries({ queryKey: ["sabores"] });
  };

  const deleteMutation = useMutation({
    mutationFn: (id: number) => api.admin.sabores.eliminar(id),
    onSuccess: () => { refrescar(); toast.success("Sabor eliminado"); },
    onError: (error) => toast.error(error instanceof Error ? error.message : "No se pudo eliminar"),
  });

  const abrir = (fn: () => void) => { setAperturas((n) => n + 1); fn(); };
  const openCreate = () => abrir(() => { setEditing(undefined); setDialogOpen(true); });
  const openEdit = (s: SaborResponse) => abrir(() => { setEditing(s); setDialogOpen(true); });

  return (
    <div className="space-y-6">
      <div className="flex items-center justify-between">
        <div>
          <h2 className="font-display text-xl font-semibold">Sabores</h2>
          <p className="text-sm text-muted-foreground">Stock en baldes, producción, ajustes y mermas.</p>
        </div>
        <Button onClick={openCreate} className="rounded-full">
          <Plus className="size-4" /> Agregar sabor
        </Button>
      </div>

      {bajoMinimo.length > 0 && (
        <div role="status" className="flex items-start gap-3 rounded-2xl border border-destructive/40 bg-card p-4 text-sm shadow-soft">
          <AlertTriangle className="mt-0.5 size-4 shrink-0 text-destructive" />
          <p>
            <strong className="font-semibold">Stock bajo el mínimo:</strong>{" "}
            {bajoMinimo.map((s) => `${s.nombre} (${formatBaldes(s.stockGramos, s.gramosPorBalde)})`).join(", ")}.
          </p>
        </div>
      )}

      <div className="rounded-2xl border border-border bg-card shadow-soft">
        {isLoading ? (
          <div className="p-6 space-y-4">
            {Array.from({ length: 4 }).map((_, i) => <Skeleton key={i} className="h-10 w-full" />)}
          </div>
        ) : sabores.length === 0 ? (
          <div className="py-12"><EmptyState icon={Droplets} title="Sin sabores" description="Agregá tu primer sabor." /></div>
        ) : (
          <Table>
            <TableHeader>
              <TableRow>
                <TableHead>Nombre</TableHead>
                <TableHead className="min-w-52">Stock</TableHead>
                <TableHead>Estado</TableHead>
                <TableHead className="text-right">Acciones</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {sabores.map((s) => (
                <TableRow key={s.idSabor}>
                  <TableCell className="font-medium">{s.nombre}</TableCell>
                  <TableCell>
                    <div className="space-y-1.5">
                      <div className="flex items-baseline justify-between gap-3">
                        <span className="font-medium">{formatBaldes(s.stockGramos, s.gramosPorBalde)}</span>
                        <span className="text-xs text-muted-foreground">{formatGramos(s.stockGramos)}</span>
                      </div>
                      <NivelStock sabor={s} escala={escala} />
                      {s.bajoMinimo && (
                        <p className="flex items-center gap-1 text-xs text-destructive">
                          <AlertTriangle className="size-3" /> Bajo el mínimo ({formatBaldes(s.stockMinimoGramos, s.gramosPorBalde)})
                        </p>
                      )}
                    </div>
                  </TableCell>
                  <TableCell className="whitespace-nowrap"><EstadoSabor sabor={s} /></TableCell>
                  <TableCell>
                    <div className="flex flex-wrap items-center justify-end gap-1">
                      <Button variant="outline" size="sm" className="rounded-full" onClick={() => abrir(() => setProduccion(s))}>
                        <PackagePlus className="size-3.5" /> Cargar producción
                      </Button>
                      <Button variant="outline" size="sm" className="rounded-full" onClick={() => abrir(() => setAjuste(s))}>
                        <Scale className="size-3.5" /> Ajuste o merma
                      </Button>
                      <Button variant="ghost" size="icon" className="rounded-full" aria-label={`Historial de ${s.nombre}`} onClick={() => setHistorial(s)}>
                        <History className="size-4" />
                      </Button>
                      <Button variant="ghost" size="icon" className="rounded-full" aria-label={`Editar ${s.nombre}`} onClick={() => openEdit(s)}>
                        <Pencil className="size-4" />
                      </Button>
                      <AlertDialog>
                        <AlertDialogTrigger asChild>
                          <Button variant="ghost" size="icon" className="rounded-full text-destructive" aria-label={`Eliminar ${s.nombre}`}>
                            <Trash2 className="size-4" />
                          </Button>
                        </AlertDialogTrigger>
                        <AlertDialogContent>
                          <AlertDialogHeader>
                            <AlertDialogTitle>Eliminar sabor</AlertDialogTitle>
                            <AlertDialogDescription>
                              ¿Eliminar &ldquo;{s.nombre}&rdquo;? Deja de estar disponible para la venta; su historial de movimientos se conserva.
                            </AlertDialogDescription>
                          </AlertDialogHeader>
                          <AlertDialogFooter>
                            <AlertDialogCancel className="rounded-full">Cancelar</AlertDialogCancel>
                            <AlertDialogAction className="rounded-full bg-destructive" onClick={() => deleteMutation.mutate(s.idSabor)}>Eliminar</AlertDialogAction>
                          </AlertDialogFooter>
                        </AlertDialogContent>
                      </AlertDialog>
                    </div>
                  </TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        )}
      </div>

      <SaborFormDialog
        key={`form-${aperturas}`}
        open={dialogOpen}
        onOpenChange={setDialogOpen}
        sabor={editing}
        onSuccess={refrescar}
      />
      <ProduccionDialog key={`prod-${aperturas}`} sabor={produccion} onOpenChange={(o) => !o && setProduccion(null)} onSuccess={refrescar} />
      <AjusteDialog key={`ajuste-${aperturas}`} sabor={ajuste} onOpenChange={(o) => !o && setAjuste(null)} onSuccess={refrescar} />
      <HistorialDialog sabor={historial} onOpenChange={(o) => !o && setHistorial(null)} />
    </div>
  );
}
