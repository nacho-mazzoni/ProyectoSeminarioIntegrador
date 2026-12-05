"use client";

import type { UseFormReturn } from "react-hook-form";
import { numeroOpcional, type ProductoFormData } from "@/lib/product-form";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";

/** Cuánto helado descuenta cada venta del producto: por peso (potes) o por bocha (cucuruchos y vasitos). */
export function ProductoConsumoFields({ form }: { form: UseFormReturn<ProductoFormData> }) {
  const errors = form.formState.errors;
  return (
    <fieldset className="space-y-4 rounded-xl border border-border p-4">
      <legend className="px-1 text-sm font-semibold">Consumo de helado</legend>
      <p className="text-xs text-muted-foreground">
        Definen cuánto stock de sabores descuenta cada venta. Los palitos y postres se dejan vacíos: solo descuentan su stock de envases.
      </p>

      <div className="space-y-2">
        <Label htmlFor="gramosPorUnidad">Gramos por unidad (potes)</Label>
        <Input id="gramosPorUnidad" type="number" min="1" step="1" placeholder="Ej: 1000 para 1 kg" {...form.register("gramosPorUnidad", { setValueAs: numeroOpcional })} className="h-11" />
        <p className="text-xs text-muted-foreground">Se reparten entre los sabores elegidos: un pote de 1 kg con 2 sabores descuenta 500 g de cada uno.</p>
        {errors.gramosPorUnidad && <p className="text-xs text-destructive">{errors.gramosPorUnidad.message}</p>}
      </div>

      <div className="grid grid-cols-3 items-end gap-3">
        <div className="space-y-2">
          <Label htmlFor="maxBochas">Máx. de bochas</Label>
          <Input id="maxBochas" type="number" min="1" step="1" {...form.register("maxBochas", { setValueAs: numeroOpcional })} className="h-11" />
          {errors.maxBochas && <p className="text-xs text-destructive">{errors.maxBochas.message}</p>}
        </div>
        <div className="space-y-2">
          <Label htmlFor="precioPorBocha">Bocha extra ($)</Label>
          <Input id="precioPorBocha" type="number" min="0" step="0.01" {...form.register("precioPorBocha", { setValueAs: numeroOpcional })} className="h-11" />
          {errors.precioPorBocha && <p className="text-xs text-destructive">{errors.precioPorBocha.message}</p>}
        </div>
        <div className="space-y-2">
          <Label htmlFor="gramosPorBocha">Gramos por bocha</Label>
          <Input id="gramosPorBocha" type="number" min="1" step="1" placeholder="Ej: 220" {...form.register("gramosPorBocha", { setValueAs: numeroOpcional })} className="h-11" />
          {errors.gramosPorBocha && <p className="text-xs text-destructive">{errors.gramosPorBocha.message}</p>}
        </div>
      </div>
      <p className="text-xs text-muted-foreground">Cucuruchos y vasitos: cada bocha descuenta sus gramos del sabor elegido.</p>
    </fieldset>
  );
}
