import { z } from "zod";

/** Para `register(..., { setValueAs })`: campo vacío = sin valor (el backend lo guarda como NULL). */
export const numeroOpcional = (v: unknown): number | undefined =>
  v === "" || v === null || v === undefined ? undefined : Number(v);

/** Esquema del formulario de producto (alta y edición). */
export const productoSchema = z
  .object({
    nombre: z.string().min(1, "El nombre es requerido"),
    idCategoria: z.coerce.number().positive("Seleccioná una categoría"),
    precioBase: z.coerce.number().positive("Debe ser un valor positivo"),
    stockEnvases: z.coerce.number().int().nonnegative("No puede ser negativo"),
    maxSabores: z.coerce.number().int().nonnegative("No puede ser negativo"),
    // Consumo de helado: por peso (potes) o por bocha (cucuruchos y vasitos). Palitos y postres: vacío.
    gramosPorUnidad: z.number({ invalid_type_error: "Ingresá un número" }).int("Debe ser un número entero").positive("Debe ser un valor positivo").optional(),
    maxBochas: z.number({ invalid_type_error: "Ingresá un número" }).int("Debe ser un número entero").positive("Debe ser un valor positivo").optional(),
    precioPorBocha: z.number({ invalid_type_error: "Ingresá un número" }).nonnegative("No puede ser negativo").optional(),
    gramosPorBocha: z.number({ invalid_type_error: "Ingresá un número" }).int("Debe ser un número entero").positive("Debe ser un valor positivo").optional(),
  })
  .superRefine((d, ctx) => {
    if (d.gramosPorUnidad !== undefined && d.gramosPorBocha !== undefined) {
      ctx.addIssue({ code: "custom", path: ["gramosPorBocha"], message: "Cargá gramos por unidad (pote) o por bocha, no ambos" });
    }
    if (d.maxBochas !== undefined && d.gramosPorBocha === undefined) {
      ctx.addIssue({ code: "custom", path: ["gramosPorBocha"], message: "Indicá cuántos gramos descuenta cada bocha" });
    }
    if (d.gramosPorBocha !== undefined && d.maxBochas === undefined) {
      ctx.addIssue({ code: "custom", path: ["maxBochas"], message: "Indicá el máximo de bochas" });
    }
    if (d.gramosPorUnidad !== undefined && d.maxSabores === 0) {
      ctx.addIssue({ code: "custom", path: ["gramosPorUnidad"], message: "Un producto sin sabores no consume helado" });
    }
  });

export type TipoConsumo = "pote" | "bocha" | "ninguno" | "otro";

/** How a product of this category uses ice cream, by category name. "otro": unknown, the form asks for everything. */
export function tipoConsumo(nombreCategoria: string): TipoConsumo {
  const lower = nombreCategoria.toLowerCase();
  if (lower.includes("cucurucho") || lower.includes("vasito")) return "bocha";
  if (lower.includes("pote")) return "pote";
  if (lower.includes("palito") || lower.includes("postre")) return "ninguno";
  return "otro";
}

export type ProductoFormData = z.infer<typeof productoSchema>;
