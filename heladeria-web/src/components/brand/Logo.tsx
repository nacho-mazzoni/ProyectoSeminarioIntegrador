import Image from "next/image";
import { BRAND_ASSETS } from "@/lib/brand-assets.generated";
import { cn } from "@/lib/utils";

/**
 * Logotipo de Rumba Habana según el manual de marca (págs. 6-8).
 *  - horizontal: isotipo a la izquierda + "Rumba Habana" en script + descriptor en versalitas.
 *  - vertical: lo mismo apilado (cartelería, portadas).
 *  - isotipo: solo el rostro de Rumbín (avatares, tapas, íconos). Mínimo 48 px.
 *  - texto: solo el logotipo manuscrito, sin isotipo.
 * `sobreOscuro` invierte el texto a crema para fondos chocolate; el isotipo queda en un círculo crema
 * (como el avatar del manual). Nunca deformar, rotar, ni agregar sombras o efectos.
 */
type Variante = "horizontal" | "vertical" | "isotipo" | "texto";
type Tamano = "sm" | "md" | "lg";

interface LogoProps {
  variante?: Variante;
  tamano?: Tamano;
  sobreOscuro?: boolean;
  /** Oculta el descriptor "Heladería artesanal" (espacios reducidos). */
  sinDescriptor?: boolean;
  className?: string;
  /** Texto accesible; vacío si el logo va junto a otro texto que ya dice "Rumba Habana". */
  alt?: string;
  priority?: boolean;
}

// Alto del isotipo en px por tamaño (el mínimo del manual es 48 px para el isotipo solo, 140 px de ancho en horizontal).
const ISOTIPO: Record<Tamano, number> = { sm: 36, md: 44, lg: 64 };
const ISOTIPO_SOLO: Record<Tamano, number> = { sm: 48, md: 64, lg: 96 };
// El isotipo mide ~1,5 veces la altura del logotipo (manual, pág. 6).
const SCRIPT: Record<Tamano, string> = { sm: "text-[1.25rem]", md: "text-[1.6rem]", lg: "text-[2.4rem]" };
const DESCRIPTOR: Record<Tamano, string> = { sm: "text-[0.5rem]", md: "text-[0.58rem]", lg: "text-[0.8rem]" };

export function Isotipo({ alto, sobreOscuro, className, alt = "", priority }: { alto: number; sobreOscuro?: boolean; className?: string; alt?: string; priority?: boolean }) {
  const a = BRAND_ASSETS.isotipo;
  const ancho = Math.round((a.width / a.height) * alto);
  const img = (
    <Image src={a.src} alt={alt} width={ancho} height={alto} priority={priority} className="shrink-0 select-none" style={{ width: ancho, height: alto }} />
  );
  if (!sobreOscuro) return <span className={cn("inline-flex shrink-0", className)}>{img}</span>;
  return (
    <span
      className={cn("inline-grid shrink-0 place-items-center rounded-full bg-crema", className)}
      style={{ width: Math.round(alto * 1.08), height: Math.round(alto * 1.08) }}
    >
      {img}
    </span>
  );
}

export function Logo({ variante = "horizontal", tamano = "md", sobreOscuro = false, sinDescriptor = false, className, alt = "Rumba Habana", priority }: LogoProps) {
  if (variante === "isotipo") {
    return <Isotipo alto={ISOTIPO_SOLO[tamano]} sobreOscuro={sobreOscuro} className={className} alt={alt} priority={priority} />;
  }

  const colorTexto = sobreOscuro ? "text-crema" : "text-chocolate";
  const texto = (
    <span className={cn("flex flex-col", variante === "vertical" ? "items-center text-center" : "items-start", colorTexto)}>
      <span className={cn("font-script leading-none whitespace-nowrap", SCRIPT[tamano])}>Rumba Habana</span>
      {!sinDescriptor && (
        <span className={cn("mt-1 font-semibold uppercase tracking-[0.32em] whitespace-nowrap", DESCRIPTOR[tamano])}>
          Heladería artesanal
        </span>
      )}
    </span>
  );

  if (variante === "texto") {
    return (
      <span className={cn("inline-flex", className)} role="img" aria-label={alt}>
        {texto}
      </span>
    );
  }

  return (
    <span
      className={cn("inline-flex items-center", variante === "vertical" ? "flex-col gap-2" : "gap-2.5", className)}
      role="img"
      aria-label={alt}
    >
      <Isotipo alto={variante === "vertical" ? ISOTIPO_SOLO[tamano] : ISOTIPO[tamano]} sobreOscuro={sobreOscuro} priority={priority} />
      {texto}
    </span>
  );
}
