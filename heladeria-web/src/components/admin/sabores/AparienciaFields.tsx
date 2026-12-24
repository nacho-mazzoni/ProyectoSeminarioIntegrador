import type { AparienciaSabor } from "@/lib/types";
import { AGREGADOS } from "@/lib/sabor-images";
import { cn } from "@/lib/utils";
import { SaborFondo } from "@/components/sabores/SaborFondo";
import { Button } from "@/components/ui/button";
import { Checkbox } from "@/components/ui/checkbox";
import { Label } from "@/components/ui/label";

// Starting points, in the tones of real ice cream; any other color can be picked with the color input.
const SUGERIDOS: [nombre: string, hex: string][] = [
  ["Crema", "#FBF6EA"], ["Vainilla", "#F4E2AC"], ["Dulce de leche", "#D9A56C"], ["Café", "#7D5539"], ["Chocolate", "#452819"],
  ["Durazno", "#EBB968"], ["Frutilla", "#E5A69F"], ["Frutos rojos", "#8A3A45"], ["Uva", "#6B4A78"], ["Menta", "#B9DCC0"],
  ["Pistacho", "#C8D48F"], ["Cielo", "#A9CBDD"],
];

/** Color and extras of a flavor in the store, with a live preview of its tile. */
export function AparienciaFields({
  nombre, value, onChange,
}: {
  nombre: string;
  value: AparienciaSabor;
  onChange: (value: AparienciaSabor) => void;
}) {
  const { color } = value;
  return (
    <fieldset className="space-y-3 rounded-md border border-border p-3">
      <legend className="px-1 text-sm font-medium">Cómo se ve en la tienda</legend>
      <div className="grid gap-4 sm:grid-cols-[1fr_10rem]">
        <div className="space-y-3">
          <div className="flex flex-wrap items-center gap-2">
            <Button type="button" size="sm" variant={color ? "outline" : "default"} aria-pressed={!color} onClick={() => onChange({ ...value, color: null })}>
              Automático
            </Button>
            <Label htmlFor="sabor-color" className="sr-only">Elegir otro color</Label>
            <input
              id="sabor-color"
              type="color"
              title="Elegir otro color"
              value={color ?? "#D4B77E"}
              onChange={(e) => onChange({ ...value, color: e.target.value.toUpperCase() })}
              className="h-8 w-12 cursor-pointer rounded-md border border-input bg-card p-0.5"
            />
          </div>
          <div role="group" aria-label="Colores sugeridos" className="flex flex-wrap gap-1.5">
            {SUGERIDOS.map(([n, hex]) => (
              <button
                key={hex}
                type="button"
                title={n}
                aria-label={n}
                aria-pressed={color === hex}
                onClick={() => onChange({ ...value, color: hex })}
                style={{ backgroundColor: hex }}
                className={cn(
                  "size-7 cursor-pointer rounded-full ring-1 ring-chocolate/30 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring",
                  color === hex && "ring-2 ring-chocolate ring-offset-2 ring-offset-card",
                )}
              />
            ))}
          </div>
          <div className="space-y-2">
            {AGREGADOS.map((a) => (
              <div key={a.campo} className="flex items-center gap-2">
                <Checkbox id={`sabor-${a.campo}`} checked={value[a.campo]} onCheckedChange={(v) => onChange({ ...value, [a.campo]: v === true })} />
                <Label htmlFor={`sabor-${a.campo}`} className="font-normal">{a.nombre}</Label>
              </div>
            ))}
          </div>
        </div>
        <div className="relative h-32 overflow-hidden rounded-md sm:h-full" role="img" aria-label="Vista previa">
          <SaborFondo sabor={{ nombre, ...value }} sizes="(min-width: 640px) 160px, 90vw" />
          <div aria-hidden="true" className="absolute inset-x-0 bottom-0 h-3/5 bg-linear-to-t from-[#2a170d]/85 via-[#2a170d]/45 to-transparent" />
          <p className="absolute inset-x-0 bottom-0 p-3 text-sm font-semibold break-words text-white">{nombre || "Nombre del sabor"}</p>
        </div>
      </div>
      <p className="text-xs text-muted-foreground">
        En automático, el color y la imagen salen del nombre. Si elegís un color o un agregado, se usa lo que marques.
      </p>
    </fieldset>
  );
}
