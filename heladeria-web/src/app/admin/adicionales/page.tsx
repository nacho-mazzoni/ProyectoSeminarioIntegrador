"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { Loader2, Plus, Pencil, Trash2, Sparkles } from "lucide-react";
import { toast } from "sonner";
import { useAuth } from "@/context/auth-context";
import { api } from "@/services/api";
import type { AdicionalRequest, AdicionalResponse } from "@/lib/types";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Switch } from "@/components/ui/switch";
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
  nombre: z.string().min(1, "El nombre es requerido"),
  precioExtra: z.coerce.number().positive("Debe ser positivo"),
  disponible: z.boolean(),
});

type FormData = z.infer<typeof schema>;

function AdicionalFormDialog({
  open, onOpenChange, adicional, onSuccess,
}: {
  open: boolean;
  onOpenChange: (v: boolean) => void;
  adicional?: AdicionalResponse;
  onSuccess: () => void;
}) {
  const form = useForm<FormData>({
    resolver: zodResolver(schema),
    defaultValues: adicional ? {
      nombre: adicional.nombre,
      precioExtra: adicional.precioExtra,
      disponible: adicional.disponible,
    } : {
      nombre: "", precioExtra: 0, disponible: true,
    },
  });

  const mutation = useMutation({
    mutationFn: (data: FormData) =>
      adicional
        ? api.admin.adicionales.actualizar(adicional.idAdicional, data)
        : api.admin.adicionales.crear(data),
    onSuccess: () => { toast.success(adicional ? "Adicional actualizado" : "Adicional creado"); onSuccess(); onOpenChange(false); },
    onError: (error) => toast.error(error instanceof Error ? error.message : "No se pudo guardar"),
  });

  // eslint-disable-next-line react-hooks/incompatible-library
  const disponible = form.watch("disponible");

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent>
        <DialogHeader>
          <DialogTitle>{adicional ? "Editar adicional" : "Nuevo adicional"}</DialogTitle>
          <DialogDescription>{adicional ? "Modificá los datos del adicional." : "Agregá un nuevo adicional."}</DialogDescription>
        </DialogHeader>
        <form onSubmit={form.handleSubmit((d) => mutation.mutate(d))} className="space-y-4">
          <div className="space-y-2">
            <Label htmlFor="adic-nombre">Nombre</Label>
            <Input id="adic-nombre" {...form.register("nombre")} className="h-11" />
          </div>
          <div className="space-y-2">
            <Label htmlFor="adic-precio">Precio extra ($)</Label>
            <Input id="adic-precio" type="number" step="0.01" min="0" {...form.register("precioExtra")} className="h-11" />
          </div>
          <div className="flex items-center gap-3">
            <Switch
              id="adic-disponible"
              checked={disponible}
              onCheckedChange={(v) => form.setValue("disponible", v)}
            />
            <Label htmlFor="adic-disponible">Disponible</Label>
          </div>
          <DialogFooter>
            <Button type="submit" disabled={mutation.isPending}>
              {mutation.isPending && <Loader2 className="size-4 animate-spin" />}
              {adicional ? "Guardar cambios" : "Crear adicional"}
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  );
}

export default function AdminAdicionalesPage() {
  const qc = useQueryClient();
  const [dialogOpen, setDialogOpen] = useState(false);
  const [editing, setEditing] = useState<AdicionalResponse | undefined>(undefined);
  const { isReady, isAuthenticated } = useAuth();

  const { data: adicionales = [], isLoading } = useQuery({
    queryKey: ["admin-adicionales"],
    queryFn: api.admin.adicionales.listar,
    enabled: isReady && isAuthenticated,
  });

  const deleteMutation = useMutation({
    mutationFn: (id: number) => api.admin.adicionales.eliminar(id),
    onSuccess: () => { qc.invalidateQueries({ queryKey: ["admin-adicionales"] }); toast.success("Adicional eliminado"); },
    onError: (error) => toast.error(error instanceof Error ? error.message : "No se pudo eliminar"),
  });

  const openCreate = () => { setEditing(undefined); setDialogOpen(true); };
  const openEdit = (a: AdicionalResponse) => { setEditing(a); setDialogOpen(true); };

  const guardar = useMutation({
    mutationFn: ({ a, cambios }: { a: AdicionalResponse; cambios: Partial<AdicionalRequest> }) =>
      api.admin.adicionales.actualizar(a.idAdicional, { nombre: a.nombre, precioExtra: a.precioExtra, disponible: a.disponible, ...cambios }),
    onSuccess: () => { qc.invalidateQueries({ queryKey: ["admin-adicionales"] }); qc.invalidateQueries({ queryKey: ["adicionales"] }); },
    onError: (error) => toast.error(error instanceof Error ? error.message : "No se pudo guardar"),
  });

  const columnas: Columna<AdicionalResponse>[] = [
    { id: "nombre", header: "Adicional", cell: (a) => <span className="font-medium">{a.nombre}</span>, orden: (a) => a.nombre.toLowerCase() },
    {
      id: "precio", header: "Precio extra", align: "right", orden: (a) => a.precioExtra,
      cell: (a) => <EditableMonto valor={a.precioExtra} etiqueta={`precio de ${a.nombre}`} onGuardar={(nuevo) => guardar.mutateAsync({ a, cambios: { precioExtra: nuevo } }).then(() => toast.success("Precio actualizado"))} />,
    },
    {
      id: "disponible", header: "Disponible", orden: (a) => Number(a.disponible),
      cell: (a) => <Switch checked={a.disponible} aria-label={`${a.disponible ? "Pausar" : "Activar"} ${a.nombre}`} onCheckedChange={(v) => guardar.mutate({ a, cambios: { disponible: v } })} />,
    },
    {
      id: "acciones", header: <span className="sr-only">Acciones</span>, align: "right",
      cell: (a) => (
        <div className="flex items-center justify-end gap-1">
          <Button variant="ghost" size="icon" aria-label={`Editar ${a.nombre}`} onClick={() => openEdit(a)}><Pencil className="size-4" /></Button>
          <AlertDialog>
            <AlertDialogTrigger asChild>
              <Button variant="ghost" size="icon" className="text-destructive" aria-label={`Eliminar ${a.nombre}`}><Trash2 className="size-4" /></Button>
            </AlertDialogTrigger>
            <AlertDialogContent>
              <AlertDialogHeader>
                <AlertDialogTitle>Eliminar adicional</AlertDialogTitle>
                <AlertDialogDescription>¿Eliminar &ldquo;{a.nombre}&rdquo;? Esta acción no se puede deshacer.</AlertDialogDescription>
              </AlertDialogHeader>
              <AlertDialogFooter>
                <AlertDialogCancel>Cancelar</AlertDialogCancel>
                <AlertDialogAction className="bg-destructive text-destructive-foreground" onClick={() => deleteMutation.mutate(a.idAdicional)}>Eliminar</AlertDialogAction>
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
          <h2 className="text-title">Adicionales</h2>
          <p className="text-sm text-muted-foreground">Gestioná los adicionales para los productos.</p>
        </div>
        <Button onClick={openCreate}>
          <Plus className="size-4" /> Agregar adicional
        </Button>
      </div>

      <DataTable
        columnas={columnas}
        datos={adicionales}
        idFila={(a) => a.idAdicional}
        cargando={isLoading}
        textoBusqueda={(a) => a.nombre}
        placeholderBusqueda="Buscar adicional…"
        ordenInicial={{ columna: "nombre", asc: true }}
        porPagina={50}
        vacio={<EmptyState icon={Sparkles} title="Sin adicionales" description="Agregá tu primer adicional." />}
      />

      <AdicionalFormDialog open={dialogOpen} onOpenChange={setDialogOpen} adicional={editing} onSuccess={() => qc.invalidateQueries({ queryKey: ["admin-adicionales"] })} />
    </div>
  );
}
