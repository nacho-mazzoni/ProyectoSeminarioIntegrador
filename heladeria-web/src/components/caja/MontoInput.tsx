"use client";

import { forwardRef } from "react";
import { cn } from "@/lib/utils";

interface MontoInputProps extends Omit<React.InputHTMLAttributes<HTMLInputElement>, "onChange" | "value" | "type"> {
  value: string;
  onChange: (value: string) => void;
  grande?: boolean;
}

/** Money field: always starts empty (the caller never pre-fills it), with a "$" prefix. */
export const MontoInput = forwardRef<HTMLInputElement, MontoInputProps>(function MontoInput(
  { value, onChange, grande, className, ...props },
  ref,
) {
  return (
    <div className="relative">
      <span
        aria-hidden="true"
        className={cn("pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-muted-foreground", grande ? "text-2xl" : "text-base")}
      >
        $
      </span>
      <input
        ref={ref}
        type="number"
        inputMode="decimal"
        min={0}
        step="0.01"
        value={value}
        onChange={(e) => onChange(e.target.value)}
        placeholder="0"
        className={cn(
          "w-full rounded-md border border-border bg-background pl-8 pr-3 font-semibold tabular-nums outline-none focus-visible:ring-2 focus-visible:ring-ring",
          grande ? "h-14 text-2xl" : "h-10 text-base",
          className,
        )}
        {...props}
      />
    </div>
  );
});
