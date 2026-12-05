import Image from "next/image";
import { BRAND_ASSETS, type BrandAssetName } from "@/lib/brand-assets.generated";
import { cn } from "@/lib/utils";

/**
 * Rumbín, la mascota. Poses de cuerpo entero (fondo transparente) y expresiones (recorte circular).
 * Siempre el mismo personaje: no se recolorea, no se estira y no se le agregan efectos (manual, pág. 16).
 */
export type PoseRumbin =
  | "logo" // lettering + personaje apoyado (hero)
  | "outline" // línea chocolate, comiendo un helado
  | "disfrutando"
  | "saludando"
  | "festejando"
  | "pensando"
  | "presentando"
  | "caminando"
  | "alegre"
  | "carcajada"
  | "sorpresa"
  | "confiado"
  | "pensativo"
  | "goloso";

const ARCHIVO: Record<PoseRumbin, BrandAssetName> = {
  logo: "rumbin-logo",
  outline: "rumbin-outline",
  disfrutando: "pose-disfrutando",
  saludando: "pose-saludando",
  festejando: "pose-festejando",
  pensando: "pose-pensando",
  presentando: "pose-presentando",
  caminando: "pose-caminando",
  alegre: "expr-alegre",
  carcajada: "expr-carcajada",
  sorpresa: "expr-sorpresa",
  confiado: "expr-confiado",
  pensativo: "expr-pensativo",
  goloso: "expr-goloso",
};

interface RumbinProps {
  pose: PoseRumbin;
  /** Alto en px; el ancho se calcula con la proporción original. */
  alto: number;
  alt?: string;
  className?: string;
  priority?: boolean;
}

export function Rumbin({ pose, alto, alt = "", className, priority }: RumbinProps) {
  const asset = BRAND_ASSETS[ARCHIVO[pose]];
  const ancho = Math.round((asset.width / asset.height) * alto);
  return (
    <Image
      src={asset.src}
      alt={alt}
      width={ancho}
      height={alto}
      priority={priority}
      className={cn("select-none object-contain", className)}
      style={{ width: ancho, height: alto }}
    />
  );
}
