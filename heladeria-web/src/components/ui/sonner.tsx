import type { CSSProperties } from "react";
import { Toaster as Sonner } from "sonner";

type ToasterProps = React.ComponentProps<typeof Sonner>;

/** Sonner paints each type with these variables: pistacho = done, terracota = error, dorado = attention. */
const PALETA = {
  "--normal-bg": "var(--card)",
  "--normal-text": "var(--chocolate)",
  "--normal-border": "var(--border)",
  "--success-bg": "var(--pistacho)",
  "--success-text": "var(--chocolate)",
  "--success-border": "var(--pistacho)",
  "--info-bg": "var(--card)",
  "--info-text": "var(--chocolate)",
  "--info-border": "var(--border)",
  "--warning-bg": "var(--dorado)",
  "--warning-text": "var(--chocolate)",
  "--warning-border": "var(--dorado)",
  "--error-bg": "var(--terracota)",
  "--error-text": "var(--crema-claro)",
  "--error-border": "var(--terracota)",
  "--border-radius": "var(--radius)",
  fontFamily: "var(--font-sans)",
} as CSSProperties;

export function Toaster(props: ToasterProps) {
  return <Sonner richColors style={PALETA} {...props} />;
}
