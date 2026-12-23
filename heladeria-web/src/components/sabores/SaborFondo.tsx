import Image from "next/image";
import type { AparienciaSabor } from "@/lib/types";
import { getSaborColor } from "@/lib/sabor-color";
import { AGREGADOS, getSaborImage, TEXTURA_NEUTRA } from "@/lib/sabor-images";
import { cn } from "@/lib/utils";

/**
 * Background of a flavor, filling its (relative) parent. What was chosen in the panel wins: the texture tinted with
 * the color, plus its layers. Without choices, the image registered for that name or the tinted texture alone.
 */
export function SaborFondo({ sabor, sizes, className }: { sabor: AparienciaSabor & { nombre: string }; sizes: string; className?: string }) {
  const agregados = AGREGADOS.filter((a) => sabor[a.campo]);
  const imagen = sabor.color || agregados.length > 0 ? undefined : getSaborImage(sabor.nombre);

  return (
    <div aria-hidden="true" style={{ backgroundColor: getSaborColor(sabor).fondo }} className={cn("absolute inset-0 isolate", className)}>
      <Image src={imagen ?? TEXTURA_NEUTRA} alt="" fill sizes={sizes} className={cn("object-cover", !imagen && "mix-blend-multiply")} />
      {agregados.map((a) => (
        <Image key={a.campo} src={a.capa} alt="" fill sizes={sizes} className="object-cover" />
      ))}
    </div>
  );
}
