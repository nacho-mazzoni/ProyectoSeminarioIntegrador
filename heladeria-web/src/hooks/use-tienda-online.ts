"use client";

import { useQuery } from "@tanstack/react-query";
import { api } from "@/services/api";

/**
 * Whether the web takes orders. Asked again every minute and when the tab comes back, so an open page notices.
 * While it loads or if it fails it counts as open: the server rejects the order anyway when it is closed.
 */
export function useTiendaOnline(habilitado = true) {
  const { data, isPending } = useQuery({
    queryKey: ["tienda-online"],
    queryFn: api.tienda.estado,
    enabled: habilitado,
    staleTime: 30_000,
    refetchInterval: 60_000,
    refetchOnWindowFocus: true,
  });
  return { cerrada: data?.abierta === false, desde: data?.desde ?? null, cargando: isPending };
}
