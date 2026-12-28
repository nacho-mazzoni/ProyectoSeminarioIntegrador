import Link from "next/link";
import { cn } from "@/lib/utils";

interface StatsCardProps {
  title: string;
  value: string | number;
  description?: string;
  /** Makes the whole card a link to the screen where the number is resolved. */
  href?: string;
  className?: string;
}

export function StatsCard({ title, value, description, href, className }: StatsCardProps) {
  const contenido = (
    <>
      <p className="text-sm text-muted-foreground">{title}</p>
      <p className="mt-1 text-2xl font-semibold tabular-nums xl:text-3xl">{value}</p>
      {description && <p className="mt-0.5 text-xs text-muted-foreground">{description}</p>}
    </>
  );
  const clase = cn("block min-w-0 rounded-lg border border-border bg-card p-4", className);
  if (!href) return <div className={clase}>{contenido}</div>;
  return (
    <Link href={href} className={cn(clase, "transition-colors hover:border-primary focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring")}>
      {contenido}
    </Link>
  );
}
