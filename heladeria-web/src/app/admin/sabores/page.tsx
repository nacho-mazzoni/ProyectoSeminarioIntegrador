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
import { getSaborColor } from "@/lib/sabor-color";
import { cn } from "@/lib/utils";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Switch } from "@/components/ui/switch";
import { DataTable, type Columna } from "@/components/admin/DataTable";
import { StatusBadge } from "@/components/shared/StatusBadge";
import { EmptyState } from "@/components/shared/EmptyState";
import { ProduccionDialog } from "@/components/admin/sabores/ProduccionDialog";
import { AparienciaFields } from "@/components/admin/sabores/AparienciaFields";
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
  color: z.string().nullable(),
  conChips: z.boolean(),
  conVetas: z.boolean(),
  conFruta: z.boolean(),
});

type FormData = z.infer<typeof schema>;

/** Nombre, tamaño del balde, stock mínimo y apariencia en la tienda. El stock en sí solo cambia con producción, ajustes y ventas. */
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
      color: sabor.color,
      conChips: sabor.conChips,
      conVetas: sabor.conVetas,
      conFruta: sabor.conFruta,
    } : {
      nombre: "", gramosPorBalde: 5000, minimoBaldes: 0, disponible: true,
      color: null, conChips: false, conVetas: false, conFruta: false,
    },
  });

  const mutation = useMutation({
    mutationFn: (data: FormData) => {
      const body = {
        nombre: data.nombre,
        gramosPorBalde: data.gramosPorBalde,
        stockMinimoGramos: baldesAGramos(data.minimoBaldes, data.gramosPorBalde),
        disponible: data.disponible,
        color: data.color,
        conChips: data.conChips,
        conVetas: data.conVetas,
        conFruta: data.conFruta,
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
  const { disponible, nombre, color, conChips, conVetas, conFruta } = form.watch();
  const sinStock = !sabor || sabor.stockGramos <= 0;

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="max-h-[92dvh] overflow-y-auto">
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
          <AparienciaFields
            nombre={nombre}
            value={{ color, conChips, conVetas, conFruta }}
            onChange={(apariencia) => form.reset({ ...form.getValues(), ...apariencia }, { keepErrors: true, keepDirty: true })}
          />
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
            <Button type="submit" disabled={mutation.isPending}>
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
      className="relative h-2 w-full min-w-28 rounded-sm bg-secondary"
    >
      <div
        className={cn("h-full rounded-sm transition-all", sabor.bajoMinimo ? "bg-destructive" : "bg-primary")}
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
  if (sabor.disponible) return <StatusBadge tono="ok">Disponible</StatusBadge>;
  return <StatusBadge tono={sabor.agotadoAuto ? "error" : "neutro"}>{sabor.agotadoAuto ? "Agotado" : "No disponible"}</StatusBadge>;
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
  const [soloBajo, setSoloBajo] = useState(false);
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

  const columnas: Columna<SaborResponse>[] = [
    { id: "nombre", header: "Sabor", cell: (s) => (
      <span className="flex items-center gap-2 font-medium">
        <span aria-hidden="true" style={{ backgroundColor: getSaborColor(s).fondo }} className="size-3.5 shrink-0 rounded-full ring-1 ring-chocolate/25" />
        {s.nombre}
      </span>
    ), orden: (s) => s.nombre.toLowerCase() },
    {
      id: "stock",
      header: "Stock",
      className: "sm:min-w-36 lg:min-w-44",
      orden: (s) => s.stockGramos,
      cell: (s) => (
        <div className="w-full space-y-1 max-sm:max-w-56">
          <div className="flex items-baseline justify-between gap-3">
            <span className="font-medium tabular-nums">{formatBaldes(s.stockGramos, s.gramosPorBalde)}</span>
            <span className="text-xs text-muted-foreground tabular-nums">{formatGramos(s.stockGramos)}</span>
          </div>
          <NivelStock sabor={s} escala={escala} />
          {s.bajoMinimo && (
            <p className="flex items-center gap-1 text-xs font-medium text-destructive">
              <AlertTriangle className="size-3" /> Bajo el mínimo ({formatBaldes(s.stockMinimoGramos, s.gramosPorBalde)})
            </p>
          )}
        </div>
      ),
    },
    { id: "estado", header: "Estado", cell: (s) => <EstadoSabor sabor={s} />, orden: (s) => Number(s.disponible) },
    {
      id: "acciones",
      header: <span className="sr-only">Acciones</span>,
      align: "right",
      cell: (s) => (
        <div className="flex items-center gap-1 max-sm:gap-0.5 sm:justify-end">
          <Button variant="outline" size="sm" onClick={() => abrir(() => setProduccion(s))}>
            <PackagePlus className="size-3.5 max-lg:hidden" /> Producción
          </Button>
          <Button variant="outline" size="sm" onClick={() => abrir(() => setAjuste(s))}>
            <Scale className="size-3.5 max-lg:hidden" /> Ajuste
          </Button>
          <Button variant="ghost" size="icon" aria-label={`Historial de ${s.nombre}`} onClick={() => setHistorial(s)}>
            <History className="size-4" />
          </Button>
          <Button variant="ghost" size="icon" aria-label={`Editar ${s.nombre}`} onClick={() => openEdit(s)}>
            <Pencil className="size-4" />
          </Button>
          <AlertDialog>
            <AlertDialogTrigger asChild>
              <Button variant="ghost" size="icon" className="text-destructive" aria-label={`Eliminar ${s.nombre}`}>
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
                <AlertDialogCancel>Cancelar</AlertDialogCancel>
                <AlertDialogAction className="bg-destructive text-destructive-foreground" onClick={() => deleteMutation.mutate(s.idSabor)}>Eliminar</AlertDialogAction>
              </AlertDialogFooter>
            </AlertDialogContent>
          </AlertDialog>
        </div>
      ),
    },
  ];

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="text-title">Sabores</h2>
          <p className="text-sm text-muted-foreground">Stock en baldes, producción, ajustes y mermas.</p>
        </div>
        <Button onClick={openCreate}>
          <Plus className="size-4" /> Agregar sabor
        </Button>
      </div>

      {bajoMinimo.length > 0 && (
        <div role="status" className="flex items-start gap-3 rounded-lg border border-destructive/40 bg-card p-3 text-sm">
          <AlertTriangle className="mt-0.5 size-4 shrink-0 text-destructive" />
          <p>
            <strong className="font-semibold">Stock bajo el mínimo:</strong>{" "}
            {bajoMinimo.map((s) => `${s.nombre} (${formatBaldes(s.stockGramos, s.gramosPorBalde)})`).join(", ")}.
          </p>
        </div>
      )}

      <DataTable
        columnas={columnas}
        datos={soloBajo ? bajoMinimo : sabores}
        idFila={(s) => s.idSabor}
        cargando={isLoading}
        textoBusqueda={(s) => s.nombre}
        placeholderBusqueda="Buscar sabor…"
        ordenInicial={{ columna: "nombre", asc: true }}
        porPagina={50}
        barra={
          <Button variant={soloBajo ? "default" : "outline"} aria-pressed={soloBajo} onClick={() => setSoloBajo((v) => !v)}>
            <AlertTriangle />
            Bajo mínimo
            <span className="rounded bg-card/30 px-1.5 text-xs tabular-nums">{bajoMinimo.length}</span>
          </Button>
        }
        vacio={<EmptyState icon={Droplets} title={soloBajo ? "Ningún sabor bajo el mínimo" : "Sin sabores"} description={soloBajo ? "Todo el stock está por encima del mínimo." : "Agregá tu primer sabor."} />}
      />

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
