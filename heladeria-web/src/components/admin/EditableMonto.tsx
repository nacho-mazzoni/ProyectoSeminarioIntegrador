"use client";

import { useRef, useState } from "react";
import { Check, Loader2, Pencil, X } from "lucide-react";
import { formatPrice } from "@/lib/cart-utils";
import { parseMonto } from "@/lib/caja-utils";

interface EditableMontoProps {
  valor: number;
  /** Saves the new amount; the field closes when it resolves and stays open (with the error toast of the caller) if it rejects. */
  onGuardar: (nuevo: number) => Promise<unknown>;
  etiqueta: string;
}

/** Amount that is edited in place: click, type, Enter saves, Esc cancels. */
export function EditableMonto({ valor, onGuardar, etiqueta }: EditableMontoProps) {
  const [editando, setEditando] = useState(false);
  const [texto, setTexto] = useState("");
  const [guardando, setGuardando] = useState(false);
  const inputRef = useRef<HTMLInputElement>(null);

  const nuevo = parseMonto(texto);
  const cambio = nuevo !== null && nuevo !== valor;

  const guardar = async () => {
    if (!cambio || guardando) { setEditando(false); return; }
    setGuardando(true);
    try {
      await onGuardar(nuevo!);
      setEditando(false);
    } catch { /* the caller shows the error; keep the field open */ } finally {
      setGuardando(false);
    }
  };

  if (!editando) {
    return (
      <button
        type="button"
        onClick={() => { setTexto(String(valor)); setEditando(true); setTimeout(() => inputRef.current?.select(), 0); }}
        aria-label={`Editar ${etiqueta}: ${formatPrice(valor)}`}
        className="group inline-flex items-center gap-1.5 rounded px-1.5 py-0.5 pointer-coarse:min-h-10 tabular-nums hover:bg-secondary focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
      >
        {formatPrice(valor)}
        <Pencil className="size-3 text-muted-foreground opacity-0 group-hover:opacity-100 pointer-coarse:opacity-100 group-focus-visible:opacity-100" aria-hidden="true" />
      </button>
    );
  }

  return (
    <span className="inline-flex items-center gap-1">
      <input
        ref={inputRef}
        autoFocus
        type="number"
        min={0}
        step="0.01"
        value={texto}
        aria-label={etiqueta}
        onChange={(e) => setTexto(e.target.value)}
        onKeyDown={(e) => {
          if (e.key === "Enter") { e.preventDefault(); void guardar(); }
          else if (e.key === "Escape") { e.preventDefault(); setEditando(false); }
        }}
        className="h-8 w-28 pointer-coarse:h-11 pointer-coarse:text-base rounded-md border border-border bg-background px-2 text-right text-sm tabular-nums outline-none focus-visible:ring-2 focus-visible:ring-ring"
      />
      <button type="button" onClick={() => void guardar()} disabled={!cambio || guardando} aria-label="Guardar" className="grid size-7 place-items-center rounded text-primary hover:bg-secondary disabled:opacity-40">
        {guardando ? <Loader2 className="size-4 animate-spin" /> : <Check className="size-4" />}
      </button>
      <button type="button" onClick={() => setEditando(false)} aria-label="Cancelar" className="grid size-7 place-items-center rounded text-muted-foreground hover:bg-secondary">
        <X className="size-4" />
      </button>
    </span>
  );
}
