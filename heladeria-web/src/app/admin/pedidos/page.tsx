"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useQuery } from "@tanstack/react-query";
import { useState } from "react";
import { Package, AlertCircle } from "lucide-react";
import { api } from "@/services/api";
import { formatPrice } from "@/lib/cart-utils";
import { OrderStatusBadge } from "@/components/orders/OrderStatusBadge";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@/components/ui/select";
import {
  Table, TableBody, TableCell, TableHead, TableHeader, TableRow,
} from "@/components/ui/table";
import { Skeleton } from "@/components/ui/skeleton";
import { EmptyState } from "@/components/shared/EmptyState";
import { useAuth } from "@/context/auth-context";
import { CONSUMIDOR_FINAL } from "@/lib/mostrador-utils";
import type { CanalVenta } from "@/lib/types";

const ESTADOS = ["PENDIENTE", "PAGADO", "RECHAZADO", "EN_PREPARACION", "EN_CAMINO", "LISTO_PARA_RETIRO", "ENTREGADO", "CANCELADO"];
const ESTADO_LABELS: Record<string, string> = { PENDIENTE: "Pendiente", PAGADO: "Pagado", RECHAZADO: "Rechazado", EN_PREPARACION: "En preparación", EN_CAMINO: "En camino", LISTO_PARA_RETIRO: "Listo para retiro", ENTREGADO: "Entregado", CANCELADO: "Cancelado" };

function getUltimoEstado(historial: { estado: string }[]): string {
  return historial.length > 0 ? historial[historial.length - 1].estado : "";
}

export default function AdminOrdersPage() {
  const [filtroEstado, setFiltroEstado] = useState("TODOS");
  const [filtroCanal, setFiltroCanal] = useState<"TODOS" | CanalVenta>("TODOS");
  const { isReady, isAuthenticated } = useAuth();
  const router = useRouter();

  const { data: orders = [], isLoading, error } = useQuery({
    queryKey: ["admin-orders", filtroEstado, filtroCanal],
    queryFn: () => api.admin.pedidos.listar(
      filtroEstado === "TODOS" ? undefined : filtroEstado,
      filtroCanal === "TODOS" ? undefined : filtroCanal,
    ),
    refetchInterval: 30_000,
    enabled: isReady && isAuthenticated,
  });

  return (
    <div className="space-y-6">
      <div>
        <h2 className="text-title">Pedidos</h2>
        <p className="text-sm text-muted-foreground">Pedidos del día de hoy, online y de mostrador.</p>
      </div>

      <div className="flex flex-wrap items-center gap-3">
           <Select value={filtroEstado} onValueChange={setFiltroEstado}>
          <SelectTrigger className="w-48 h-10 rounded-full">
            <SelectValue placeholder="Todos los estados" />
          </SelectTrigger>
          <SelectContent>
             <SelectItem value="TODOS">Todos los estados</SelectItem>
             {ESTADOS.map((e) => (
               <SelectItem key={e} value={e}>{ESTADO_LABELS[e]}</SelectItem>
            ))}
          </SelectContent>
        </Select>
        <Select value={filtroCanal} onValueChange={(v) => setFiltroCanal(v as "TODOS" | CanalVenta)}>
          <SelectTrigger className="w-48 h-10 rounded-full">
            <SelectValue placeholder="Todos los canales" />
          </SelectTrigger>
          <SelectContent>
            <SelectItem value="TODOS">Todos los canales</SelectItem>
            <SelectItem value="ONLINE">Online</SelectItem>
            <SelectItem value="MOSTRADOR">Mostrador</SelectItem>
          </SelectContent>
        </Select>
      </div>

      <div className="overflow-x-auto rounded-2xl border border-border bg-card shadow-soft">
        {isLoading ? (
          <div className="p-6 space-y-4">
            {Array.from({ length: 5 }).map((_, i) => (
              <Skeleton key={i} className="h-12 w-full" />
            ))}
          </div>
        ) : error ? (
          <div className="py-12">
            <EmptyState icon={AlertCircle} title="Error al cargar" description={error.message} />
          </div>
        ) : orders.length === 0 ? (
          <div className="py-12">
             <EmptyState icon={Package} title="Sin pedidos hoy" description={filtroEstado !== "TODOS" || filtroCanal !== "TODOS" ? "No hay pedidos de hoy con esos filtros." : "Esta vista muestra solo los pedidos de hoy; los anteriores no se listan."} />
          </div>
        ) : (
          <Table>
            <TableHeader>
              <TableRow>
                <TableHead className="w-16">ID</TableHead>
                <TableHead>Cliente</TableHead>
                 <TableHead>Seguimiento</TableHead><TableHead>Fecha</TableHead>
                <TableHead>Total</TableHead>
                <TableHead>Canal</TableHead>
                <TableHead>Estado</TableHead>
                <TableHead className="text-right w-24">Acción</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
                {orders.map((o) => (
                <TableRow
                  key={o.idPedido}
                  className="cursor-pointer"
                  onPointerEnter={() => router.prefetch(`/admin/pedidos/${o.idPedido}`)}
                  onClick={() => router.push(`/admin/pedidos/${o.idPedido}`)}
                >
                   <TableCell className="text-muted-foreground">#{o.idPedido}</TableCell>
                   <TableCell className="font-medium">{o.cliente ?? <span className="text-muted-foreground">{CONSUMIDOR_FINAL}</span>}</TableCell>
                   <TableCell className="text-sm text-muted-foreground">{o.numeroSeguimiento ?? `RH-${o.idPedido}`}</TableCell>
                  <TableCell className="text-sm text-muted-foreground">
                    {new Date(o.fecha).toLocaleDateString("es-AR", {
                      day: "2-digit", month: "2-digit", year: "numeric", hour: "2-digit", minute: "2-digit",
                    })}
                  </TableCell>
                  <TableCell>{formatPrice(o.total)}</TableCell>
                  <TableCell className="text-sm">
                    {o.canal === "MOSTRADOR" ? (
                      <Badge variant="secondary" className="rounded-full">Mostrador</Badge>
                    ) : (
                      <span className="capitalize">Online · {o.metodoEntrega}</span>
                    )}
                  </TableCell>
                  <TableCell><OrderStatusBadge status={getUltimoEstado(o.historial)} /></TableCell>
                  <TableCell className="text-right">
                    <Button asChild variant="outline" size="sm" className="rounded-full" onClick={(e) => e.stopPropagation()}>
                      <Link href={`/admin/pedidos/${o.idPedido}`}>Ver</Link>
                    </Button>
                  </TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        )}
      </div>
    </div>
  );
}
