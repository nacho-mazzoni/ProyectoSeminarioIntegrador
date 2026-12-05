"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { Loader2, Plus, Pencil, Trash2, Truck } from "lucide-react";
import { toast } from "sonner";
import { useAuth } from "@/context/auth-context";
import { api } from "@/services/api";
import type { ZonaEnvioResponse } from "@/lib/types";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { EmptyState } from "@/components/shared/EmptyState";
import { DataTable, type Columna } from "@/components/admin/DataTable";
import { EditableMonto } from "@/components/admin/EditableMonto";
import {
  Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle,
} from "@/components/ui/dialog";
import {
  AlertDialog, AlertDialogAction, AlertDialogCancel, AlertDialogContent, AlertDialogDescription,
  AlertDialogFooter, AlertDialogHeader, AlertDialogTitle, AlertDialogTrigger,
} from "@/components/ui/alert-dialog";

const schema = z.object({
  nombreZona: z.string().min(1, "El nombre de la zona es requerido"),
  costoEnvio: z.coerce.number().positive("Debe ser positivo"),
});

type FormData = z.infer<typeof schema>;

function ZonaFormDialog({
  open, onOpenChange, zona, onSuccess,
}: {
  open: boolean;
  onOpenChange: (v: boolean) => void;
  zona?: ZonaEnvioResponse;
  onSuccess: () => void;
}) {
  const form = useForm<FormData>({
    resolver: zodResolver(schema),
    defaultValues: zona ? {
      nombreZona: zona.nombreZona,
      costoEnvio: zona.costoEnvio,
    } : {
      nombreZona: "", costoEnvio: 0,
    },
  });

  const mutation = useMutation({
    mutationFn: (data: FormData) =>
      zona
        ? api.admin.zonas.actualizar(zona.idZona, data)
        : api.admin.zonas.crear(data),
    onSuccess: () => { toast.success(zona ? "Zona actualizada" : "Zona creada"); onSuccess(); onOpenChange(false); },
    onError: (error) => toast.error(error instanceof Error ? error.message : "No se pudo guardar"),
  });

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent>
        <DialogHeader>
          <DialogTitle>{zona ? "Editar zona" : "Nueva zona"}</DialogTitle>
          <DialogDescription>{zona ? "Modificá los datos de la zona." : "Agregá una nueva zona de envío."}</DialogDescription>
        </DialogHeader>
        <form onSubmit={form.handleSubmit((d) => mutation.mutate(d))} className="space-y-4">
          <div className="space-y-2">
            <Label htmlFor="zona-nombre">Nombre de la zona</Label>
            <Input id="zona-nombre" {...form.register("nombreZona")} placeholder="Ej: Centro" className="h-11" />
          </div>
          <div className="space-y-2">
            <Label htmlFor="zona-costo">Costo de envío ($)</Label>
            <Input id="zona-costo" type="number" step="0.01" min="0" {...form.register("costoEnvio")} className="h-11" />
          </div>
          <DialogFooter>
            <Button type="submit" disabled={mutation.isPending}>
              {mutation.isPending && <Loader2 className="size-4 animate-spin" />}
              {zona ? "Guardar cambios" : "Crear zona"}
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  );
}

export default function AdminZonasPage() {
  const qc = useQueryClient();
  const [dialogOpen, setDialogOpen] = useState(false);
  const [editing, setEditing] = useState<ZonaEnvioResponse | undefined>(undefined);
  const { isReady, isAuthenticated } = useAuth();

  const { data: zonas = [], isLoading } = useQuery({
    queryKey: ["admin-zonas"],
    queryFn: api.admin.zonas.listar,
    enabled: isReady && isAuthenticated,
  });

  const deleteMutation = useMutation({
    mutationFn: (id: number) => api.admin.zonas.eliminar(id),
    onSuccess: () => { qc.invalidateQueries({ queryKey: ["admin-zonas"] }); toast.success("Zona eliminada"); },
    onError: (error) => toast.error(error instanceof Error ? error.message : "No se pudo eliminar"),
  });

  const openCreate = () => { setEditing(undefined); setDialogOpen(true); };
  const openEdit = (z: ZonaEnvioResponse) => { setEditing(z); setDialogOpen(true); };

  const costo = useMutation({
    mutationFn: ({ z, nuevo }: { z: ZonaEnvioResponse; nuevo: number }) =>
      api.admin.zonas.actualizar(z.idZona, { nombreZona: z.nombreZona, costoEnvio: nuevo }),
    onSuccess: () => { qc.invalidateQueries({ queryKey: ["admin-zonas"] }); qc.invalidateQueries({ queryKey: ["zonas"] }); toast.success("Costo actualizado"); },
    onError: (error) => toast.error(error instanceof Error ? error.message : "No se pudo guardar"),
  });

  const columnas: Columna<ZonaEnvioResponse>[] = [
    { id: "nombre", header: "Zona", cell: (z) => <span className="font-medium">{z.nombreZona}</span>, orden: (z) => z.nombreZona.toLowerCase() },
    {
      id: "costo", header: "Costo de envío", align: "right", orden: (z) => z.costoEnvio,
      cell: (z) => <EditableMonto valor={z.costoEnvio} etiqueta={`costo de ${z.nombreZona}`} onGuardar={(nuevo) => costo.mutateAsync({ z, nuevo })} />,
    },
    {
      id: "acciones", header: <span className="sr-only">Acciones</span>, align: "right",
      cell: (z) => (
        <div className="flex items-center justify-end gap-1">
          <Button variant="ghost" size="icon" aria-label={`Editar ${z.nombreZona}`} onClick={() => openEdit(z)}><Pencil className="size-4" /></Button>
          <AlertDialog>
            <AlertDialogTrigger asChild>
              <Button variant="ghost" size="icon" className="text-destructive" aria-label={`Eliminar ${z.nombreZona}`}><Trash2 className="size-4" /></Button>
            </AlertDialogTrigger>
            <AlertDialogContent>
              <AlertDialogHeader>
                <AlertDialogTitle>Eliminar zona</AlertDialogTitle>
                <AlertDialogDescription>¿Eliminar &ldquo;{z.nombreZona}&rdquo;? Esta acción no se puede deshacer.</AlertDialogDescription>
              </AlertDialogHeader>
              <AlertDialogFooter>
                <AlertDialogCancel>Cancelar</AlertDialogCancel>
                <AlertDialogAction className="bg-destructive text-destructive-foreground" onClick={() => deleteMutation.mutate(z.idZona)}>Eliminar</AlertDialogAction>
              </AlertDialogFooter>
            </AlertDialogContent>
          </AlertDialog>
        </div>
      ),
    },
  ];

  return (
    <div className="space-y-4">
      <div className="flex items-center justify-between">
        <div>
          <h2 className="text-title">Zonas de envío</h2>
          <p className="text-sm text-muted-foreground">Gestioná las zonas de cobertura de delivery.</p>
        </div>
        <Button onClick={openCreate}>
          <Plus className="size-4" /> Agregar zona
        </Button>
      </div>

      <DataTable
        columnas={columnas}
        datos={zonas}
        idFila={(z) => z.idZona}
        cargando={isLoading}
        textoBusqueda={(z) => z.nombreZona}
        placeholderBusqueda="Buscar zona…"
        ordenInicial={{ columna: "nombre", asc: true }}
        porPagina={50}
        vacio={<EmptyState icon={Truck} title="Sin zonas" description="Agregá tu primera zona de envío." />}
      />

      <ZonaFormDialog open={dialogOpen} onOpenChange={setDialogOpen} zona={editing} onSuccess={() => qc.invalidateQueries({ queryKey: ["admin-zonas"] })} />
    </div>
  );
}
