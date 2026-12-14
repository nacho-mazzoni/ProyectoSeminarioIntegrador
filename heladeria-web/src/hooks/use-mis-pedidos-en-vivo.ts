"use client";

import { useEffect, useState } from "react";
import { useQueryClient } from "@tanstack/react-query";
import { toast } from "sonner";
import { escucharMisPedidos } from "@/services/api";
import { mensajeEnVivo } from "@/lib/avisos-cliente";
import { tituloConContador, type EventoSse } from "@/lib/avisos-utils";

function dormir(ms: number, signal: AbortSignal): Promise<void> {
  return new Promise((resolve) => {
    const t = setTimeout(resolve, ms);
    signal.addEventListener("abort", () => { clearTimeout(t); resolve(); }, { once: true });
  });
}

/**
 * Mantiene "Mis pedidos" al día (fase 1): escucha /api/pedidos/stream y recarga los pedidos ante
 * cada cambio, con un aviso ("¡Aceptamos tu pedido!") y el contador en el título si la pestaña
 * no está a la vista. Si se corta, reconecta (1 s, 2 s, 4 s… hasta 30 s) y vuelve a pedir la lista.
 * Devuelve si la conexión en vivo está activa.
 */
export function useMisPedidosEnVivo(habilitado: boolean): boolean {
  const qc = useQueryClient();
  const [conectado, setConectado] = useState(false);

  useEffect(() => {
    if (!habilitado) return;
    const ctrl = new AbortController();
    let sinLeer = 0;
    let yaConecto = false;
    // "Tomado" and "en preparación" both mean accepted: one toast per order and step.
    const avisados = new Set<string>();

    const recargar = () => qc.invalidateQueries({ queryKey: ["orders"] });
    const alVolver = () => {
      if (!document.hidden && sinLeer > 0) {
        sinLeer = 0;
        document.title = tituloConContador(document.title, 0);
      }
    };
    const alPush = (e: MessageEvent) => {
      if (e.data?.tipo === "rumba-push") recargar();
    };

    const onEvento = (e: EventoSse) => {
      if (e.evento === "conectado") {
        setConectado(true);
        if (yaConecto) recargar(); // reconexión: pudo cambiar algo mientras estuvo cortado
        yaConecto = true;
        return;
      }
      if (e.evento !== "pedido-estado") return;
      recargar();
      try {
        const datos = JSON.parse(e.datos) as { idPedido: number; tipo?: string | null };
        const mensaje = mensajeEnVivo(datos.idPedido, datos.tipo);
        if (!mensaje) return;
        const clave = `${datos.idPedido}-${datos.tipo}`;
        if (avisados.has(clave)) return;
        avisados.add(clave);
        if (datos.tipo === "CANCELADO") toast.error(mensaje);
        else toast.success(mensaje);
        if (document.hidden) {
          sinLeer += 1;
          document.title = tituloConContador(document.title, sinLeer);
        }
      } catch {
        // evento ilegible: igual ya se recargó la lista
      }
    };

    document.addEventListener("visibilitychange", alVolver);
    navigator.serviceWorker?.addEventListener("message", alPush);

    (async () => {
      let intento = 0;
      while (!ctrl.signal.aborted) {
        const fin = await escucharMisPedidos(onEvento, ctrl.signal);
        setConectado(false);
        if (fin === "no-autorizado" || ctrl.signal.aborted) return;
        intento += 1;
        await dormir(Math.min(30_000, 1000 * 2 ** Math.min(intento - 1, 5)), ctrl.signal);
      }
    })();

    return () => {
      ctrl.abort();
      document.removeEventListener("visibilitychange", alVolver);
      navigator.serviceWorker?.removeEventListener("message", alPush);
      document.title = tituloConContador(document.title, 0);
    };
  }, [habilitado, qc]);

  return conectado;
}
