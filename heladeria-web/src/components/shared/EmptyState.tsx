import { cn } from "@/lib/utils";
import type { LucideIcon } from "lucide-react";
import type { ReactNode } from "react";
import { Rumbin, type PoseRumbin } from "@/components/brand/Rumbin";

interface EmptyStateProps {
  icon: LucideIcon;
  title: string;
  description?: string;
  action?: ReactNode;
  /** En la tienda, Rumbín acompaña el estado vacío en lugar del ícono. */
  rumbin?: PoseRumbin;
  className?: string;
}

export function EmptyState({ icon: Icon, title, description, action, rumbin, className }: EmptyStateProps) {
  return (
    <div
      className={cn(
        "flex flex-col items-center justify-center rounded-2xl border border-dashed border-border bg-card/60 px-6 py-16 text-center",
        className,
      )}
    >
      {rumbin ? (
        <Rumbin pose={rumbin} alto={128} className="mb-4 h-32 w-auto" />
      ) : (
        <div className="mb-5 grid size-16 place-items-center rounded-lg bg-secondary text-primary">
          <Icon className="size-7" aria-hidden="true" />
        </div>
      )}
      <h3 className="text-xl font-semibold text-foreground">{title}</h3>
      {description && <p className="mt-2 max-w-sm text-sm text-muted-foreground">{description}</p>}
      {action && <div className="mt-6">{action}</div>}
    </div>
  );
}
