"use client";

import { useQuery } from "@tanstack/react-query";
import { api } from "@/services/api";

/** The shop's account for transfers; `null` = the store does not take them. */
export function useDatosTransferencia(habilitado: boolean) {
  return useQuery({
    queryKey: ["datos-transferencia"],
    queryFn: api.pedidos.transferencia,
    enabled: habilitado,
    staleTime: 30 * 60_000,
  });
}
