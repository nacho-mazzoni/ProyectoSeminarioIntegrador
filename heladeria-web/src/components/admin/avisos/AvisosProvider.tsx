"use client";

import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState, type ReactNode } from "react";
import { usePathname } from "next/navigation";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { toast } from "sonner";
import { api, escucharAvisos } from "@/services/api";
import { useAuth } from "@/context/auth-context";
import { idsNuevos, tituloConContador, type EventoSse } from "@/lib/avisos-utils";
import { desbloquearAudio, sonar } from "@/lib/sonido";
import type { AvisoPedido, PedidoResponse } from "@/lib/types";
import { PedidoPanel } from "@/components/pedidos/PedidoPanel";

/** Same key the orders page always used: the person's choice is kept. */
export const SONIDO_KEY = "rumba-habana-sonido-pedidos";
const CLAVE_PENDIENTES = ["avisos-pendientes"] as const;
/** The beep repeats while some order waits for somebody. */
const REPETIR_MS = 15_000;

interface AvisosValue {
  /** Online orders waiting for somebody, oldest first. */
  pendientes: AvisoPedido[];
  /** Live connection (SSE) up; when down, the 30 s poll keeps working. */
  conectado: boolean;
  sonido: boolean;
  alternarSonido: () => void;
  tomar: (idPedido: number) => void;
  /** Order being taken right now (button spinner). */
  tomando: number | null;
  /** Opens the order panel over whatever screen is open. */
  ver: (idPedido: number) => void;
}

const AvisosContext = createContext<AvisosValue | null>(null);

/** Null outside the back office (or for customers). */
export function useAvisos(): AvisosValue | null {
  return useContext(AvisosContext);
}

function dormir(ms: number, signal: AbortSignal): Promise<void> {
  return new Promise((resolve) => {
    const t = setTimeout(resolve, ms);
    signal.addEventListener("abort", () => { clearTimeout(t); resolve(); }, { once: true });
  });
}

/**
 * Online order alerts for every back-office screen (counter, cash, orders...): live stream (SSE)
 * with a 30 s poll as a fallback, a beep that repeats every 15 s until somebody takes the order,
 * the counter in the tab title and the order panel opened from the banner.
 */
export function AvisosProvider({ children }: { children: ReactNode }) {
  const { user, isReady, isAuthenticated } = useAuth();
  const queryClient = useQueryClient();
  const pathname = usePathname();
  const habilitado = isReady && isAuthenticated && (user?.rol === "ADMINISTRADOR" || user?.rol === "CAJERO");
  const [conectado, setConectado] = useState(false);
  const [sonido, setSonido] = useState(true);
  const [verId, setVerId] = useState<number | null>(null);

  const { data: pendientes = [] } = useQuery({
    queryKey: CLAVE_PENDIENTES,
    queryFn: () => api.notificaciones.pendientes(),
    enabled: habilitado,
    refetchInterval: 30_000,
    refetchIntervalInBackground: true,
    staleTime: 0,
  });

  // --- Live stream -------------------------------------------------------------------------
  useEffect(() => {
    if (!habilitado) return;
    const ctrl = new AbortController();
    const refrescar = () => {
      queryClient.invalidateQueries({ queryKey: CLAVE_PENDIENTES });
      queryClient.invalidateQueries({ queryKey: ["admin-orders"] });
    };
    let espera = 1_000;
    const onEvento = ({ evento, datos }: EventoSse) => {
      switch (evento) {
        case "conectado":
          setConectado(true);
          espera = 1_000;
          refrescar(); // whatever arrived while we were disconnected
          break;
        case "pedido-nuevo":
        case "transferencia-avisada":
          try {
            const aviso = JSON.parse(datos) as AvisoPedido;
            queryClient.setQueryData<AvisoPedido[]>(CLAVE_PENDIENTES, (prev = []) =>
              prev.some((p) => p.idPedido === aviso.idPedido) ? prev : [...prev, aviso]);
          } catch { /* malformed: the refresh below fixes it */ }
          refrescar();
          break;
        case "pedido-estado":
        case "pedido-tomado":
        case "aviso-cerrado":
          refrescar();
          break;
      }
    };
    (async () => {
      while (!ctrl.signal.aborted) {
        const fin = await escucharAvisos(onEvento, ctrl.signal);
        setConectado(false);
        if (ctrl.signal.aborted || fin === "no-autorizado") return;
        await dormir(espera, ctrl.signal);
        espera = Math.min(espera * 2, 30_000);
      }
    })();
    return () => ctrl.abort();
  }, [habilitado, queryClient]);

  // --- Sound -------------------------------------------------------------------------------
  useEffect(() => {
    // eslint-disable-next-line react-hooks/set-state-in-effect
    try { setSonido(localStorage.getItem(SONIDO_KEY) !== "0"); } catch { /* ignore */ }
    // Browsers block audio until the first click or key press after loading the page.
    const desbloquear = () => {
      desbloquearAudio();
      window.removeEventListener("pointerdown", desbloquear, true);
      window.removeEventListener("keydown", desbloquear, true);
    };
    window.addEventListener("pointerdown", desbloquear, true);
    window.addEventListener("keydown", desbloquear, true);
    return () => {
      window.removeEventListener("pointerdown", desbloquear, true);
      window.removeEventListener("keydown", desbloquear, true);
    };
  }, []);

  const alternarSonido = useCallback(() => {
    setSonido((prev) => {
      try { localStorage.setItem(SONIDO_KEY, prev ? "0" : "1"); } catch { /* ignore */ }
      if (!prev) { desbloquearAudio(); sonar(); } // confirms it works
      return !prev;
    });
  }, []);

  const vistos = useRef<Set<number> | null>(null);
  useEffect(() => {
    if (vistos.current && idsNuevos(vistos.current, pendientes).length > 0 && sonido) sonar();
    vistos.current = new Set(pendientes.map((p) => p.idPedido));
  }, [pendientes, sonido]);

  const hayPendientes = pendientes.length > 0;
  useEffect(() => {
    if (!hayPendientes || !sonido) return;
    const id = setInterval(sonar, REPETIR_MS);
    return () => clearInterval(id);
  }, [hayPendientes, sonido]);

  // --- Tab title: "(2) Rumba Habana" -------------------------------------------------------
  const cantidad = pendientes.length;
  useEffect(() => {
    const aplicar = () => {
      const titulo = tituloConContador(document.title, cantidad);
      if (titulo !== document.title) document.title = titulo;
    };
    aplicar();
    // Next.js rewrites the title on navigation: put the counter back.
    const nodo = document.querySelector("title");
    const observer = nodo ? new MutationObserver(aplicar) : null;
    if (nodo) observer?.observe(nodo, { childList: true, characterData: true, subtree: true });
    return () => {
      observer?.disconnect();
      document.title = tituloConContador(document.title, 0);
    };
  }, [cantidad, pathname]);

  // --- Take / view -------------------------------------------------------------------------
  const actualizarPedido = useCallback((p: PedidoResponse) => {
    queryClient.setQueryData<PedidoResponse>(["admin-orders", "detalle", p.idPedido], p);
    queryClient.invalidateQueries({ queryKey: ["admin-orders"] });
    queryClient.invalidateQueries({ queryKey: ["admin-dashboard"] });
  }, [queryClient]);

  const tomarMut = useMutation({
    mutationFn: (id: number) => api.admin.pedidos.tomar(id),
    onSuccess: (p) => {
      queryClient.setQueryData<AvisoPedido[]>(CLAVE_PENDIENTES, (prev = []) => prev.filter((a) => a.idPedido !== p.idPedido));
      actualizarPedido(p);
      toast.success(`Pedido #${p.idPedido} tomado`);
    },
    onError: (err) => {
      toast.error(err instanceof Error ? err.message : "No se pudo tomar el pedido");
      queryClient.invalidateQueries({ queryKey: CLAVE_PENDIENTES });
    },
  });

  const { data: detalle = null } = useQuery({
    queryKey: ["admin-orders", "detalle", verId],
    queryFn: () => api.admin.pedidos.obtener(verId!),
    enabled: habilitado && verId !== null,
    staleTime: 0,
  });

  const cambiar = useMutation({
    mutationFn: ({ pedido, estado, motivo }: { pedido: PedidoResponse; estado: string; motivo?: string }) =>
      api.admin.pedidos.cambiarEstado(pedido.idPedido, { estado, motivo }),
    onSuccess: (p) => {
      actualizarPedido(p);
      queryClient.invalidateQueries({ queryKey: CLAVE_PENDIENTES });
      queryClient.invalidateQueries({ queryKey: ["turno-actual"] });
      queryClient.invalidateQueries({ queryKey: ["caja-resumen"] });
    },
    onError: (err) => toast.error(err instanceof Error ? err.message : "No se pudo cambiar el estado"),
  });

  const valor = useMemo<AvisosValue>(() => ({
    pendientes,
    conectado,
    sonido,
    alternarSonido,
    tomar: (id) => tomarMut.mutate(id),
    tomando: tomarMut.isPending ? (tomarMut.variables ?? null) : null,
    ver: setVerId,
  }), [pendientes, conectado, sonido, alternarSonido, tomarMut]);

  return (
    <AvisosContext.Provider value={valor}>
      {children}
      <PedidoPanel
        pedido={verId !== null && detalle?.idPedido === verId ? detalle : null}
        procesando={cambiar.isPending || tomarMut.isPending}
        onClose={() => setVerId(null)}
        onCambiarEstado={(pedido, estado, motivo) =>
          cambiar.mutate({ pedido, estado, motivo }, { onSuccess: () => { if (estado === "CANCELADO") setVerId(null); } })}
        onTomar={(pedido) => tomarMut.mutate(pedido.idPedido)}
      />
    </AvisosContext.Provider>
  );
}
