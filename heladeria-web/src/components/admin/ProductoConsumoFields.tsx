"use client";

import type { UseFormReturn } from "react-hook-form";
import { numeroOpcional, tipoConsumo, type ProductoFormData } from "@/lib/product-form";
import type { ProductoResponse } from "@/lib/types";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";

type Form = UseFormReturn<ProductoFormData>;
type Campo = "gramosPorUnidad" | "maxBochas" | "precioPorBocha" | "gramosPorBocha";

function CampoNumero({ form, campo, label, step = "1", min = "1", placeholder }: { form: Form; campo: Campo; label: string; step?: string; min?: string; placeholder?: string }) {
  const error = form.formState.errors[campo];
  return (
    <div className="space-y-2">
      <Label htmlFor={campo}>{label}</Label>
      <Input id={campo} type="number" min={min} step={step} placeholder={placeholder} {...form.register(campo, { setValueAs: numeroOpcional })} className="h-11" />
      {error && <p className="text-xs text-destructive">{error.message}</p>}
    </div>
  );
}

const PrecioBocha = ({ form }: { form: Form }) => (
  <CampoNumero form={form} campo="precioPorBocha" label="Precio por bocha extra ($)" min="0" step="0.01" />
);

/** New product: how much ice cream it holds, according to its category. It can't be changed afterwards. */
export function ProductoConsumoFields({ form, categoria }: { form: Form; categoria: string }) {
  const tipo = tipoConsumo(categoria);
  if (!categoria || tipo === "ninguno") return null;

  return (
    <fieldset className="space-y-4 rounded-xl border border-border p-4">
      <legend className="px-1 text-sm font-semibold">Contenido</legend>
      <p className="text-xs text-muted-foreground">
        Es lo que cada venta descuenta del stock de sabores. Revisalo bien: después de crear el producto no se puede modificar.
      </p>
      {tipo !== "bocha" && (
        <div className="space-y-2">
          <CampoNumero form={form} campo="gramosPorUnidad" label="Gramos por unidad" placeholder="Ej: 1000 para 1 kg" />
          <p className="text-xs text-muted-foreground">Se reparten entre los sabores elegidos.</p>
        </div>
      )}
      {tipo !== "pote" && (
        <div className="grid grid-cols-2 items-end gap-3">
          <CampoNumero form={form} campo="maxBochas" label="Máx. de bochas" />
          <CampoNumero form={form} campo="gramosPorBocha" label="Gramos por bocha" placeholder="Ej: 220" />
          <PrecioBocha form={form} />
        </div>
      )}
    </fieldset>
  );
}

/** Existing product: the content is read-only; scoop products can change the price of the extra scoop. */
export function ProductoConsumoFijo({ form, product }: { form: Form; product: ProductoResponse }) {
  const porBocha = product.maxBochas != null;
  // A tub created without its weight doesn't take flavor stock: let it be completed once.
  const faltaPeso = !porBocha && product.gramosPorUnidad == null && tipoConsumo(product.categoria.nombre) === "pote";
  if (!porBocha && product.gramosPorUnidad == null && !faltaPeso) return null;

  return (
    <fieldset className="space-y-4 rounded-xl border border-border p-4">
      <legend className="px-1 text-sm font-semibold">Contenido</legend>
      {faltaPeso ? (
        <>
          <p className="text-sm text-destructive">Falta cargar el peso: hasta entonces, vender este pote no descuenta stock de sabores.</p>
          <CampoNumero form={form} campo="gramosPorUnidad" label="Gramos por unidad" placeholder="Ej: 250 para 1/4 kg" />
          <p className="text-xs text-muted-foreground">Una vez guardado no se puede modificar.</p>
        </>
      ) : (
        <p className="text-sm">
          {porBocha
            ? `Hasta ${product.maxBochas} bochas de ${product.gramosPorBocha} g. Cada una se descuenta del sabor elegido.`
            : `${product.gramosPorUnidad} g por unidad, repartidos entre los sabores elegidos.`}
          <span className="block text-xs text-muted-foreground">No se puede modificar.</span>
        </p>
      )}
      {porBocha && <PrecioBocha form={form} />}
    </fieldset>
  );
}
