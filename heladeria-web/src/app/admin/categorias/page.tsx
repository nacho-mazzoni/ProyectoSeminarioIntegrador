"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { Loader2, Plus, Pencil, Trash2, Tags } from "lucide-react";
import { toast } from "sonner";
import { useAuth } from "@/context/auth-context";
import { api } from "@/services/api";
import type { CategoriaResponse } from "@/lib/types";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Switch } from "@/components/ui/switch";
import { EmptyState } from "@/components/shared/EmptyState";
import { DataTable, type Columna } from "@/components/admin/DataTable";
import { StatusBadge } from "@/components/shared/StatusBadge";
import {
  Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle,
} from "@/components/ui/dialog";
import {
  AlertDialog, AlertDialogAction, AlertDialogCancel, AlertDialogContent, AlertDialogDescription,
  AlertDialogFooter, AlertDialogHeader, AlertDialogTitle, AlertDialogTrigger,
} from "@/components/ui/alert-dialog";

const schema = z.object({
  nombre: z.string().min(1, "El nombre es requerido"),
  requiereSabores: z.boolean(),
});

type FormData = z.infer<typeof schema>;

function CategoriaFormDialog({
  open, onOpenChange, categoria, onSuccess,
}: {
  open: boolean;
  onOpenChange: (v: boolean) => void;
  categoria?: CategoriaResponse;
  onSuccess: () => void;
}) {
  const form = useForm<FormData>({
    resolver: zodResolver(schema),
    defaultValues: categoria ? {
      nombre: categoria.nombre,
      requiereSabores: categoria.requiereSabores,
    } : {
      nombre: "", requiereSabores: false,
    },
  });

  const mutation = useMutation({
    mutationFn: (data: FormData) =>
      categoria
        ? api.admin.categorias.actualizar(categoria.idCategoria, data)
        : api.admin.categorias.crear(data),
    onSuccess: () => { toast.success(categoria ? "Categoría actualizada" : "Categoría creada"); onSuccess(); onOpenChange(false); },
    onError: (error) => toast.error(error instanceof Error ? error.message : "No se pudo guardar"),
  });

  // eslint-disable-next-line react-hooks/incompatible-library
  const requiereSabores = form.watch("requiereSabores");

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent>
        <DialogHeader>
          <DialogTitle>{categoria ? "Editar categoría" : "Nueva categoría"}</DialogTitle>
          <DialogDescription>{categoria ? "Modificá los datos de la categoría." : "Agregá una nueva categoría."}</DialogDescription>
        </DialogHeader>
        <form onSubmit={form.handleSubmit((d) => mutation.mutate(d))} className="space-y-4">
          <div className="space-y-2">
            <Label htmlFor="cat-nombre">Nombre</Label>
            <Input id="cat-nombre" {...form.register("nombre")} className="h-11" />
          </div>
          <div className="flex items-center gap-3">
            <Switch
              id="cat-sabores"
              checked={requiereSabores}
              onCheckedChange={(v) => form.setValue("requiereSabores", v)}
            />
            <Label htmlFor="cat-sabores">Requiere selección de sabores</Label>
          </div>
          <DialogFooter>
            <Button type="submit" disabled={mutation.isPending}>
              {mutation.isPending && <Loader2 className="size-4 animate-spin" />}
              {categoria ? "Guardar cambios" : "Crear categoría"}
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  );
}

export default function AdminCategoriasPage() {
  const qc = useQueryClient();
  const [dialogOpen, setDialogOpen] = useState(false);
  const [editing, setEditing] = useState<CategoriaResponse | undefined>(undefined);
  const { isReady, isAuthenticated } = useAuth();

  const { data: categorias = [], isLoading } = useQuery({
    queryKey: ["admin-categorias"],
    queryFn: api.admin.categorias.listar,
    enabled: isReady && isAuthenticated,
  });

  const deleteMutation = useMutation({
    mutationFn: (id: number) => api.admin.categorias.eliminar(id),
    onSuccess: () => { qc.invalidateQueries({ queryKey: ["admin-categorias"] }); toast.success("Categoría eliminada"); },
    onError: (error) => toast.error(error instanceof Error ? error.message : "No se pudo eliminar"),
  });

  const openCreate = () => { setEditing(undefined); setDialogOpen(true); };
  const openEdit = (c: CategoriaResponse) => { setEditing(c); setDialogOpen(true); };

  const columnas: Columna<CategoriaResponse>[] = [
    { id: "nombre", header: "Categoría", cell: (c) => <span className="font-medium">{c.nombre}</span>, orden: (c) => c.nombre.toLowerCase() },
    { id: "sabores", header: "Requiere gustos", cell: (c) => <StatusBadge tono={c.requiereSabores ? "curso" : "neutro"}>{c.requiereSabores ? "Sí" : "No"}</StatusBadge>, orden: (c) => Number(c.requiereSabores) },
    {
      id: "acciones", header: <span className="sr-only">Acciones</span>, align: "right",
      cell: (c) => (
        <div className="flex items-center justify-end gap-1">
          <Button variant="ghost" size="icon" aria-label={`Editar ${c.nombre}`} onClick={() => openEdit(c)}><Pencil className="size-4" /></Button>
          <AlertDialog>
            <AlertDialogTrigger asChild>
              <Button variant="ghost" size="icon" className="text-destructive" aria-label={`Eliminar ${c.nombre}`}><Trash2 className="size-4" /></Button>
            </AlertDialogTrigger>
            <AlertDialogContent>
              <AlertDialogHeader>
                <AlertDialogTitle>Eliminar categoría</AlertDialogTitle>
                <AlertDialogDescription>¿Eliminar &ldquo;{c.nombre}&rdquo;? Esta acción no se puede deshacer.</AlertDialogDescription>
              </AlertDialogHeader>
              <AlertDialogFooter>
                <AlertDialogCancel>Cancelar</AlertDialogCancel>
                <AlertDialogAction className="bg-destructive text-destructive-foreground" onClick={() => deleteMutation.mutate(c.idCategoria)}>Eliminar</AlertDialogAction>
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
          <h2 className="text-title">Categorías</h2>
          <p className="text-sm text-muted-foreground">Gestioná las categorías de productos.</p>
        </div>
        <Button onClick={openCreate}>
          <Plus className="size-4" /> Agregar categoría
        </Button>
      </div>

      <DataTable
        columnas={columnas}
        datos={categorias}
        idFila={(c) => c.idCategoria}
        cargando={isLoading}
        ordenInicial={{ columna: "nombre", asc: true }}
        vacio={<EmptyState icon={Tags} title="Sin categorías" description="Agregá tu primera categoría." />}
      />

      <CategoriaFormDialog open={dialogOpen} onOpenChange={setDialogOpen} categoria={editing} onSuccess={() => qc.invalidateQueries({ queryKey: ["admin-categorias"] })} />
    </div>
  );
}
