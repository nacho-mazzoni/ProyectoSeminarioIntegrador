"use client";

import Link from "next/link";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { IceCreamCone, Pencil, Plus, Trash2 } from "lucide-react";
import { toast } from "sonner";
import { api } from "@/services/api";
import { useAuth } from "@/context/auth-context";
import type { ProductoRequest, ProductoResponse } from "@/lib/types";
import { DataTable, type Columna } from "@/components/admin/DataTable";
import { EditableMonto } from "@/components/admin/EditableMonto";
import { EmptyState } from "@/components/shared/EmptyState";
import { AlertDialog, AlertDialogAction, AlertDialogCancel, AlertDialogContent, AlertDialogDescription, AlertDialogFooter, AlertDialogHeader, AlertDialogTitle, AlertDialogTrigger } from "@/components/ui/alert-dialog";
import { Button } from "@/components/ui/button";
import { Switch } from "@/components/ui/switch";

/** Same payload the edit form sends, rebuilt from the row so a price change does not touch anything else. */
function aRequest(p: ProductoResponse, cambios: Partial<ProductoRequest>): ProductoRequest {
  return {
    nombre: p.nombre,
    stockEnvases: p.stockEnvases,
    precioBase: p.precioBase,
    maxSabores: p.maxSabores,
    idCategoria: p.categoria.idCategoria,
    ...(p.maxBochas != null ? { maxBochas: p.maxBochas } : {}),
    ...(p.precioPorBocha != null ? { precioPorBocha: p.precioPorBocha } : {}),
    ...(p.gramosPorUnidad != null ? { gramosPorUnidad: p.gramosPorUnidad } : {}),
    ...(p.gramosPorBocha != null ? { gramosPorBocha: p.gramosPorBocha } : {}),
    ...cambios,
  };
}

export default function AdminProductsPage() {
  const qc = useQueryClient();
  const { isReady, isAuthenticated } = useAuth();

  const { data: products = [], isLoading, error } = useQuery({
    queryKey: ["admin-products"],
    queryFn: api.admin.productos.listar,
    enabled: isReady && isAuthenticated,
  });
  const refreshProducts = () => { qc.invalidateQueries({ queryKey: ["admin-products"] }); qc.invalidateQueries({ queryKey: ["products"] }); };

  const availability = useMutation({
    mutationFn: ({ id, activo }: { id: number; activo: boolean }) => api.admin.productos.cambiarDisponibilidad(id, activo),
    // Optimistic: flip the switch on screen immediately, roll back if the server refuses.
    onMutate: async ({ id, activo }) => {
      await qc.cancelQueries({ queryKey: ["admin-products"] });
      const previous = qc.getQueryData<ProductoResponse[]>(["admin-products"]);
      qc.setQueryData<ProductoResponse[]>(["admin-products"], (list) => list?.map((p) => (p.idProducto === id ? { ...p, activo } : p)));
      return { previous };
    },
    onError: (err, _vars, ctx) => {
      if (ctx?.previous) qc.setQueryData(["admin-products"], ctx.previous);
      toast.error(err instanceof Error ? err.message : "No se pudo actualizar la disponibilidad");
    },
    onSettled: () => refreshProducts(),
  });

  const precio = useMutation({
    mutationFn: ({ p, nuevo }: { p: ProductoResponse; nuevo: number }) =>
      api.admin.productos.actualizar(p.idProducto, aRequest(p, { precioBase: nuevo })),
    onSuccess: () => { refreshProducts(); toast.success("Precio actualizado"); },
    onError: (err) => toast.error(err instanceof Error ? err.message : "No se pudo actualizar el precio"),
  });

  const remove = useMutation({
    mutationFn: api.admin.productos.eliminar,
    onSuccess: () => { refreshProducts(); toast.success("Producto dado de baja"); },
    onError: (err) => toast.error(err instanceof Error ? err.message : "No se pudo dar de baja el producto"),
  });

  const columnas: Columna<ProductoResponse>[] = [
    { id: "nombre", header: "Producto", cell: (p) => <span className="font-medium">{p.nombre}</span>, orden: (p) => p.nombre.toLowerCase() },
    { id: "categoria", header: "Categoría", cell: (p) => p.categoria.nombre, orden: (p) => p.categoria.nombre, ocultarDebajo: "sm" },
    {
      id: "precio",
      header: "Precio",
      align: "right",
      orden: (p) => p.precioBase,
      cell: (p) => (
        <EditableMonto
          valor={p.precioBase}
          etiqueta={`precio de ${p.nombre}`}
          onGuardar={(nuevo) => precio.mutateAsync({ p, nuevo })}
        />
      ),
    },
    {
      id: "stock",
      header: "Stock",
      align: "right",
      orden: (p) => p.stockEnvases,
      cell: (p) => p.stockEnvases === 0
        ? <span className="font-semibold text-destructive">Sin stock</span>
        : <span className="tabular-nums">{p.stockEnvases}</span>,
    },
    { id: "sabores", header: "Máx. gustos", align: "right", orden: (p) => p.maxSabores, cell: (p) => <span className="tabular-nums">{p.maxSabores}</span>, ocultarDebajo: "lg" },
    {
      id: "activo",
      header: "Disponible",
      orden: (p) => Number(p.activo),
      cell: (p) => (
        <Switch
          checked={p.activo}
          aria-label={`${p.activo ? "Pausar" : "Reactivar"} ${p.nombre}`}
          onCheckedChange={(activo) => availability.mutate({ id: p.idProducto, activo })}
        />
      ),
    },
    {
      id: "acciones",
      header: <span className="sr-only">Acciones</span>,
      align: "right",
      cell: (p) => (
        <div className="flex items-center justify-end gap-1">
          <Button asChild variant="outline" size="sm">
            <Link href={`/admin/productos/${p.idProducto}/edit`}><Pencil className="size-3.5" /> Editar</Link>
          </Button>
          <AlertDialog>
            <AlertDialogTrigger asChild>
              <Button variant="ghost" size="icon" className="text-destructive" aria-label={`Dar de baja ${p.nombre}`}><Trash2 className="size-4" /></Button>
            </AlertDialogTrigger>
            <AlertDialogContent>
              <AlertDialogHeader>
                <AlertDialogTitle>Dar de baja producto</AlertDialogTitle>
                <AlertDialogDescription>Se quitará del catálogo público. Los pedidos históricos conservarán su referencia.</AlertDialogDescription>
              </AlertDialogHeader>
              <AlertDialogFooter>
                <AlertDialogCancel>Cancelar</AlertDialogCancel>
                <AlertDialogAction className="bg-destructive text-destructive-foreground" onClick={() => remove.mutate(p.idProducto)}>Dar de baja</AlertDialogAction>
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
          <h2 className="text-title">Productos</h2>
          <p className="text-sm text-muted-foreground">Tocá un precio para editarlo; el interruptor pausa o reactiva el producto.</p>
        </div>
        <Button asChild>
          <Link href="/admin/productos/new"><Plus className="size-4" /> Nuevo producto</Link>
        </Button>
      </div>
      {error ? (
        <p className="text-sm text-destructive">No se pudo cargar el catálogo: {error.message}</p>
      ) : (
        <DataTable
          columnas={columnas}
          datos={products}
          idFila={(p) => p.idProducto}
          cargando={isLoading}
          textoBusqueda={(p) => `${p.nombre} ${p.categoria.nombre}`}
          placeholderBusqueda="Buscar producto…"
          ordenInicial={{ columna: "categoria", asc: true }}
          porPagina={50}
          vacio={<EmptyState icon={IceCreamCone} title="Sin productos" description="Todavía no hay productos cargados." />}
        />
      )}
    </div>
  );
}
