"use client";

import { useParams, useRouter } from "next/navigation";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { Loader2 } from "lucide-react";
import { toast } from "sonner";
import { api } from "@/services/api";
import { ApiError } from "@/services/api";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@/components/ui/select";
import { Skeleton } from "@/components/ui/skeleton";
import { useAuth } from "@/context/auth-context";
import { productoSchema, type ProductoFormData } from "@/lib/product-form";
import { ProductoConsumoFijo } from "@/components/admin/ProductoConsumoFields";

type FormData = ProductoFormData;

export default function EditProductPage() {
  const { id } = useParams<{ id: string }>();
  const router = useRouter();
  const productId = Number(id);
  const qc = useQueryClient();
  const { isReady, isAuthenticated } = useAuth();

  const { data: product, isLoading: prodLoading } = useQuery({
    // The public endpoint hides paused and out-of-stock products, and those also need editing.
    queryKey: ["admin-products"],
    queryFn: api.admin.productos.listar,
    select: (lista) => lista.find((p) => p.idProducto === productId),
    enabled: isReady && isAuthenticated && !isNaN(productId),
  });

  const { data: categories = [], isLoading: catLoading } = useQuery({
    queryKey: ["categories"],
    queryFn: api.categorias.listar,
    enabled: isReady && isAuthenticated,
  });

  const form = useForm<FormData>({
    resolver: zodResolver(productoSchema),
    // Fresh data (e.g. a sale moved the stock) never wipes what the person already typed.
    resetOptions: { keepDirtyValues: true },
    values: product ? {
      nombre: product.nombre,
      idCategoria: product.categoria.idCategoria,
      precioBase: product.precioBase,
      stockEnvases: product.stockEnvases,
      maxSabores: product.maxSabores,
      gramosPorUnidad: product.gramosPorUnidad ?? undefined,
      maxBochas: product.maxBochas ?? undefined,
      precioPorBocha: product.precioPorBocha ?? undefined,
      gramosPorBocha: product.gramosPorBocha ?? undefined,
    } : undefined,
  });

  const mutation = useMutation({
    mutationFn: ({ stockEnvases, ...data }: FormData) => {
      // The stock the form was filled in with; sent only if the person typed another one.
      const visto = product?.stockEnvases;
      return api.admin.productos.actualizar(productId, stockEnvases === visto ? data : { ...data, stockEnvases, stockEnvasesAnterior: visto });
    },
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ["products"] });
      qc.invalidateQueries({ queryKey: ["admin-products"] });
      qc.invalidateQueries({ queryKey: ["product", productId] });
      toast.success("Producto actualizado");
      router.push("/admin/productos");
    },
    onError: (error) => {
      if (error instanceof ApiError) {
        Object.entries(error.fieldErrors).forEach(([field, message]) => form.setError(field as keyof FormData, { message }));
      }
      toast.error(error instanceof Error ? error.message : "No se pudo actualizar el producto");
      // The stock may have moved: bring the current one.
      qc.invalidateQueries({ queryKey: ["admin-products"] });
    },
  });

  const onSubmit = (data: FormData) => mutation.mutate(data);
  // eslint-disable-next-line react-hooks/incompatible-library
  const idCategoria = form.watch("idCategoria");

  if (prodLoading || catLoading) {
    return (
      <div className="space-y-6">
        <Skeleton className="h-8 w-48" />
        <Skeleton className="h-96 w-full rounded-lg" />
      </div>
    );
  }

  if (!product) {
    return <p className="text-muted-foreground">Producto no encontrado.</p>;
  }

  return (
    <div className="mx-auto max-w-lg space-y-6">
      <div>
        <h2 className="text-title">Editar producto</h2>
        <p className="text-sm text-muted-foreground">Modificá los datos del producto.</p>
      </div>

      <form onSubmit={form.handleSubmit(onSubmit)} className="rounded-lg border border-border bg-card p-6 space-y-5">
        <div className="space-y-2">
          <Label htmlFor="nombre">Nombre</Label>
          <Input id="nombre" {...form.register("nombre")} className="h-11" />
          {form.formState.errors.nombre && (
            <p className="text-xs text-destructive">{form.formState.errors.nombre.message}</p>
          )}
        </div>

        <div className="space-y-2">
          <Label htmlFor="categoria">Categoría</Label>
          <Select
            value={String(idCategoria)}
            // Radix reports "" while the form is still being filled in: that is nobody's choice.
            onValueChange={(v) => { if (v) form.setValue("idCategoria", Number(v)); }}
          >
            <SelectTrigger id="categoria" className="h-11">
              <SelectValue placeholder="Seleccionar categoría" />
            </SelectTrigger>
            <SelectContent>
              {categories.map((c) => (
                <SelectItem key={c.idCategoria} value={String(c.idCategoria)}>
                  {c.nombre}
                </SelectItem>
              ))}
            </SelectContent>
          </Select>
          {form.formState.errors.idCategoria && (
            <p className="text-xs text-destructive">{form.formState.errors.idCategoria.message}</p>
          )}
        </div>

        <div className="grid grid-cols-2 gap-4">
          <div className="space-y-2">
            <Label htmlFor="precioBase">Precio base ($)</Label>
            <Input id="precioBase" type="number" step="0.01" min="0" {...form.register("precioBase")} className="h-11" />
            {form.formState.errors.precioBase && (
              <p className="text-xs text-destructive">{form.formState.errors.precioBase.message}</p>
            )}
          </div>
          <div className="space-y-2">
            <Label htmlFor="stockEnvases">Stock</Label>
            <Input id="stockEnvases" type="number" min="0" {...form.register("stockEnvases")} className="h-11" />
            {form.formState.errors.stockEnvases && (
              <p className="text-xs text-destructive">{form.formState.errors.stockEnvases.message}</p>
            )}
          </div>
        </div>

        {/* Scoop products take one flavor per scoop, so their maximum is part of the fixed content. */}
        {product.maxBochas == null && (
          <div className="space-y-2">
            <Label htmlFor="maxSabores">Máximo de sabores</Label>
            <Input id="maxSabores" type="number" min="0" {...form.register("maxSabores")} className="h-11" />
            {form.formState.errors.maxSabores && (
              <p className="text-xs text-destructive">{form.formState.errors.maxSabores.message}</p>
            )}
          </div>
        )}

        <ProductoConsumoFijo form={form} product={product} />

        <div className="flex gap-3 pt-2">
          <Button type="button" variant="outline" className="" onClick={() => router.back()}>
            Cancelar
          </Button>
          <Button type="submit" className="" disabled={mutation.isPending}>
            {mutation.isPending && <Loader2 className="size-4 animate-spin" />}
            Guardar cambios
          </Button>
        </div>
      </form>
    </div>
  );
}
