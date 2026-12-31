"use client";

import { useEffect, useRef, useState, type MouseEvent, type ReactNode } from "react";
import { BellRing, Volume2, VolumeX } from "lucide-react";
import { etiquetaEspera, minutosDesde } from "@/lib/pedidos-utils";
import { pagoAviso, resumenAviso } from "@/lib/avisos-utils";
import { cn } from "@/lib/utils";
import { Button } from "@/components/ui/button";
import { useAvisos } from "./AvisosProvider";

/** Clicking the banner must not move the focus: the counter (POS) keeps its keyboard shortcuts. */
const sinFoco = (e: MouseEvent) => e.preventDefault();

/**
 * Fixed band at the top of every back-office screen while an online order waits for somebody:
 * the oldest one with "Ver" and "Tomar". It never takes the focus nor listens to the keyboard,
 * so a half-loaded sale at the counter is not disturbed. Color always goes with text.
 */
export function AvisoPedidos({ className }: { className?: string }) {
  const avisos = useAvisos();
  const [ahora, setAhora] = useState(() => Date.now());
  useEffect(() => {
    const id = setInterval(() => setAhora(Date.now()), 30_000);
    return () => clearInterval(id);
  }, []);

  if (!avisos || avisos.pendientes.length === 0) return null;
  const { pendientes, tomar, tomando, ver, sonido, alternarSonido } = avisos;
  const primero = pendientes[0];
  const resto = pendientes.length - 1;
  // A transfer to check is not taken: somebody looks at the account and answers from the order panel.
  const revisar = !!primero.transferenciaAvisadaEn;
  const espera = minutosDesde(primero.transferenciaAvisadaEn ?? primero.fecha, ahora);

  return (
    <Banda
      className={className}
    >
      <BellRing className="size-5 shrink-0 motion-safe:animate-pulse" aria-hidden="true" />
      <div className="min-w-0 flex-1">
        <p className="truncate text-sm font-semibold">
          {revisar ? "Revisar transferencia · " : <span className="sr-only">Nuevo pedido online: </span>}
          {resumenAviso(primero)}
        </p>
        <p className="truncate text-xs">
          {revisar ? "El cliente avisó que ya transfirió" : pagoAviso(primero.metodoPago)} · espera {etiquetaEspera(espera)}
          {primero.items.length > 0 && <> · {primero.items.join(" · ")}</>}
        </p>
      </div>
      {resto > 0 && (
        <span className="rounded bg-crema-claro px-2 py-0.5 text-xs font-semibold tabular-nums">
          +{resto} {resto === 1 ? "pedido más" : "pedidos más"}
        </span>
      )}
      <div className="flex items-center gap-2">
        <Button
          type="button"
          size="icon"
          variant="ghost"
          className="size-9 text-chocolate hover:bg-crema-claro/60"
          onMouseDown={sinFoco}
          onClick={alternarSonido}
          aria-pressed={sonido}
          aria-label={sonido ? "Silenciar el aviso" : "Activar el sonido del aviso"}
          title={sonido ? "Silenciar el aviso" : "Activar el sonido del aviso"}
        >
          {sonido ? <Volume2 /> : <VolumeX />}
        </Button>
        {revisar ? (
          <Button type="button" className="h-9" onMouseDown={sinFoco} onClick={() => ver(primero.idPedido)}>
            Revisar
          </Button>
        ) : (
          <>
            <Button type="button" variant="outline" className="h-9 border-chocolate/40 bg-crema-claro" onMouseDown={sinFoco} onClick={() => ver(primero.idPedido)}>
              Ver
            </Button>
            <Button type="button" className="h-9" onMouseDown={sinFoco} loading={tomando === primero.idPedido} onClick={() => tomar(primero.idPedido)}>
              Tomar
            </Button>
          </>
        )}
      </div>
    </Banda>
  );
}

/**
 * The band itself. Publishes its height as --alto-aviso so full-height screens (the POS has no
 * page scroll) can make room for it.
 */
function Banda({ className, children }: { className?: string; children: ReactNode }) {
  const ref = useRef<HTMLDivElement>(null);
  useEffect(() => {
    const nodo = ref.current;
    if (!nodo) return;
    const raiz = document.documentElement;
    const observer = new ResizeObserver(() => raiz.style.setProperty("--alto-aviso", `${nodo.offsetHeight}px`));
    observer.observe(nodo);
    return () => {
      observer.disconnect();
      raiz.style.removeProperty("--alto-aviso");
    };
  }, []);
  return (
    <div
      ref={ref}
      role="status"
      aria-live="polite"
      className={cn(
        "z-20 flex flex-wrap items-center gap-x-3 gap-y-2 border-b-2 border-caramelo bg-dorado px-3 py-2 text-chocolate sm:px-4",
        className,
      )}
    >
      {children}
    </div>
  );
}

/** Number of orders waiting, for the "Pedidos" menu entry (nothing when there are none). */
export function ContadorPedidos({ className }: { className?: string }) {
  const avisos = useAvisos();
  const n = avisos?.pendientes.length ?? 0;
  if (n === 0) return null;
  return (
    <span className={cn("grid min-w-5 place-items-center rounded-full bg-dorado px-1.5 text-xs font-semibold tabular-nums text-chocolate", className)}>
      {n}
      <span className="sr-only"> {n === 1 ? "pedido sin atender" : "pedidos sin atender"}</span>
    </span>
  );
}
