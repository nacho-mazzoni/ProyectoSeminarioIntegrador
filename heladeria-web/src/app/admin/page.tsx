"use client";

import { useQuery } from "@tanstack/react-query";
import { useState } from "react";
import Link from "next/link";
import { Package, IceCreamCone, Users, DollarSign, AlertCircle, AlertTriangle, Droplets, Receipt, TrendingUp } from "lucide-react";
import { BarChart, Bar, Cell, XAxis, YAxis, CartesianGrid, Tooltip, ResponsiveContainer } from "recharts";
import { api } from "@/services/api";
import { formatPrice } from "@/lib/cart-utils";
import { formatBaldes } from "@/lib/stock-utils";
import { StatsCard } from "@/components/admin/StatsCard";
import { Skeleton } from "@/components/ui/skeleton";
import { EmptyState } from "@/components/shared/EmptyState";
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@/components/ui/select";
import { Button } from "@/components/ui/button";
import { useAuth } from "@/context/auth-context";
import type { CanalVenta } from "@/lib/types";

const CANAL_OPCIONES: { value: "TODOS" | CanalVenta; label: string }[] = [
  { value: "TODOS", label: "Todos los canales" },
  { value: "ONLINE", label: "Online" },
  { value: "MOSTRADOR", label: "Mostrador" },
];

const ESTADO_COLORS: Record<string, string> = {
  PENDIENTE: "var(--dorado)",
  PAGADO: "var(--pistacho)",
  EN_PREPARACION: "var(--caramelo)",
  EN_CAMINO: "var(--caramelo)",
  LISTO_PARA_RETIRO: "var(--caramelo)",
  ENTREGADO: "var(--chocolate)",
  CANCELADO: "var(--terracota)",
  RECHAZADO: "var(--terracota)",
};

const MESES_OPCIONES = [
  { value: 3, label: "3 meses" },
  { value: 6, label: "6 meses" },
  { value: 9, label: "9 meses" },
  { value: 12, label: "12 meses" },
];

const MESES_ES: Record<string, string> = {
  "01": "Ene", "02": "Feb", "03": "Mar", "04": "Abr",
  "05": "May", "06": "Jun", "07": "Jul", "08": "Ago",
  "09": "Sep", "10": "Oct", "11": "Nov", "12": "Dic",
};

function formatMesLabel(mes: string): string {
  const [year, month] = mes.split("-");
  return `${MESES_ES[month] ?? month} ${year.slice(2)}`;
}

export default function AdminDashboard() {
  const { isReady, isAuthenticated } = useAuth();
  const [meses, setMeses] = useState(6);
  const [filtroCanal, setFiltroCanal] = useState<"TODOS" | CanalVenta>("TODOS");
  const canal = filtroCanal === "TODOS" ? undefined : filtroCanal;
  const [desde, setDesde] = useState(() => new Date(Date.now() - 30 * 86400000).toISOString().slice(0, 10));
  const [hasta, setHasta] = useState(() => new Date().toISOString().slice(0, 10));
  const setRange = (days: number) => {
    setHasta(new Date().toISOString().slice(0, 10));
    setDesde(new Date(Date.now() - days * 86400000).toISOString().slice(0, 10));
  };

  const { data: stats, isLoading, error } = useQuery({
    queryKey: ["admin-dashboard-stats", canal],
    queryFn: () => api.admin.dashboard.stats(canal),
    placeholderData: (previo) => previo,
    enabled: isReady && isAuthenticated,
  });

  const { data: ingresosMensuales, isLoading: loadingIngresos } = useQuery({
    queryKey: ["admin-ingresos-mensuales", meses, canal],
    queryFn: () => api.admin.dashboard.ingresosMensuales(meses, canal),
    enabled: isReady && isAuthenticated,
  });
  const reporteQuery = useQuery({
    queryKey: ["admin-reporte-ingresos", desde, hasta, canal],
    queryFn: () => api.reportes.ingresos(new Date(`${desde}T00:00:00`).toISOString(), new Date(`${hasta}T23:59:59`).toISOString(), canal),
    enabled: isReady && isAuthenticated && !!desde && !!hasta && desde <= hasta,
  });
  // KPIs of the day: delivered sales of today (same channel filter) and counter lines without flavours.
  const hoyQuery = useQuery({
    queryKey: ["admin-kpi-hoy", canal],
    queryFn: () => {
      const d = new Date();
      const inicio = new Date(d.getFullYear(), d.getMonth(), d.getDate(), 0, 0, 0);
      const fin = new Date(d.getFullYear(), d.getMonth(), d.getDate(), 23, 59, 59);
      return api.reportes.ingresos(inicio.toISOString(), fin.toISOString(), canal);
    },
    refetchInterval: 60_000,
    enabled: isReady && isAuthenticated,
  });
  const gustosQuery = useQuery({
    queryKey: ["gustos-pendientes"],
    queryFn: api.mostrador.gustosPendientes,
    refetchInterval: 60_000,
    enabled: isReady && isAuthenticated,
  });
  const rankingQuery = useQuery({
    queryKey: ["admin-reporte-dashboard", canal],
    queryFn: () => api.reportes.dashboard(canal),
    enabled: isReady && isAuthenticated,
  });

  if (isLoading) {
    return (
      <div className="space-y-6">
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          {Array.from({ length: 5 }).map((_, i) => (
            <Skeleton key={i} className="h-28 w-full rounded-lg" />
          ))}
        </div>
        <Skeleton className="h-72 w-full rounded-lg" />
        <Skeleton className="h-64 w-full rounded-lg" />
      </div>
    );
  }

  if (error) {
    return (
      <EmptyState
        icon={AlertCircle}
        title="Error al cargar estadísticas"
        description={error.message}
      />
    );
  }

  if (!stats) return null;

  const chartData = ingresosMensuales?.map((ing) => ({
    mes: formatMesLabel(ing.mes),
    total: ing.total,
    cantidad: ing.cantidad,
  })) ?? [];

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <p className="text-sm text-muted-foreground">
          {filtroCanal === "TODOS" ? "Ventas online y del mostrador." : `Solo ventas ${filtroCanal === "ONLINE" ? "online" : "del mostrador"}.`}
        </p>
        <Select value={filtroCanal} onValueChange={(v) => setFiltroCanal(v as "TODOS" | CanalVenta)}>
          <SelectTrigger className="h-9 w-48" aria-label="Canal de venta">
            <SelectValue />
          </SelectTrigger>
          <SelectContent>
            {CANAL_OPCIONES.map((op) => (
              <SelectItem key={op.value} value={op.value}>{op.label}</SelectItem>
            ))}
          </SelectContent>
        </Select>
      </div>

      <section aria-label="Hoy" className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        <StatsCard title="Vendido hoy" value={hoyQuery.data ? formatPrice(hoyQuery.data.totalIngresos) : "—"} icon={DollarSign} description={hoyQuery.data ? `${hoyQuery.data.cantidadPedidos} ${hoyQuery.data.cantidadPedidos === 1 ? "venta" : "ventas"}` : undefined} />
        <StatsCard title="Ticket promedio" value={hoyQuery.data ? formatPrice(hoyQuery.data.promedio) : "—"} icon={TrendingUp} description="Ventas entregadas de hoy" />
        <StatsCard title="Pedidos por atender" value={stats.pedidosPendientes} icon={Receipt} description="Pendientes de pago o preparación" />
        <StatsCard title="Sabores bajo mínimo" value={(stats.saboresBajoMinimo ?? []).length} icon={Droplets} description={(gustosQuery.data?.length ?? 0) > 0 ? `${gustosQuery.data!.length} ventas con gustos sin cargar` : "Gustos del mostrador al día"} />
      </section>

      {(stats.saboresBajoMinimo ?? []).length > 0 && (
        <section role="alert" className="rounded-lg border border-destructive/40 bg-card p-5">
          <div className="flex flex-wrap items-start justify-between gap-3">
            <div className="flex items-start gap-3">
              <AlertTriangle className="mt-0.5 size-5 shrink-0 text-destructive" />
              <div>
                <h2 className="text-lg font-semibold">Sabores bajo el stock mínimo</h2>
                <p className="text-sm text-muted-foreground">Conviene cargar producción pronto.</p>
              </div>
            </div>
            <Link href="/admin/sabores" className="text-sm font-medium text-primary underline-offset-2 hover:underline">
              Ir a sabores
            </Link>
          </div>
          <ul className="mt-4 grid gap-2 sm:grid-cols-2 lg:grid-cols-3">
            {stats.saboresBajoMinimo.map((s) => (
              <li key={s.idSabor} className="flex items-center justify-between gap-3 rounded-lg bg-secondary/50 px-3 py-2 text-sm">
                <span className="font-medium">{s.nombre}{!s.disponible && <span className="ml-1.5 text-xs font-normal text-destructive">agotado</span>}</span>
                <span className="text-muted-foreground">
                  {formatBaldes(s.stockGramos, s.gramosPorBalde)} / mín. {formatBaldes(s.stockMinimoGramos, s.gramosPorBalde)}
                </span>
              </li>
            ))}
          </ul>
        </section>
      )}

      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-5">
        <StatsCard title="Productos" value={stats.totalProductos} icon={IceCreamCone} />
        <StatsCard title="Pedidos totales" value={stats.totalPedidos} icon={Package} />
        <StatsCard
          title="Pedidos pendientes"
          value={stats.pedidosPendientes}
          icon={Package}
          description="Requieren atención"
        />
        <StatsCard title="Usuarios" value={stats.totalUsuarios} icon={Users} />
        <StatsCard
          title="Ingresos del mes"
          value={formatPrice(stats.ingresosMes)}
          icon={DollarSign}
          description="Pedidos entregados"
        />
      </div>

      <div className="grid gap-6 lg:grid-cols-2">
        <div className="rounded-lg border border-border bg-card p-6">
          <h2 className="mb-4 text-lg font-semibold">Pedidos por estado</h2>
          {stats.pedidosPorEstado.length === 0 ? (
            <p className="text-sm text-muted-foreground">Sin datos</p>
          ) : (
            <div className="h-72">
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={stats.pedidosPorEstado} margin={{ top: 10, right: 10, left: -10, bottom: 5 }}>
                  <CartesianGrid strokeDasharray="3 3" stroke="var(--border)" />
                  <XAxis dataKey="estado" tick={{ fontSize: 12, fill: "var(--muted-foreground)" }} />
                  <YAxis tick={{ fontSize: 12, fill: "var(--muted-foreground)" }} allowDecimals={false} />
                  <Tooltip
                    contentStyle={{
                      background: "var(--card)",
                      border: "1px solid var(--border)",
                      borderRadius: "0.5rem",
                      fontSize: "0.875rem",
                    }}
                  />
                  <Bar dataKey="cantidad" radius={[4, 4, 0, 0]}>
                    {stats.pedidosPorEstado.map((entry) => (
                      <Cell key={entry.estado} fill={ESTADO_COLORS[entry.estado] ?? "var(--secondary)"} />
                    ))}
                  </Bar>
                </BarChart>
              </ResponsiveContainer>
            </div>
          )}
        </div>

        <div className="rounded-lg border border-border bg-card p-6">
          <h2 className="mb-4 text-lg font-semibold">Productos más vendidos</h2>
          {stats.productosMasVendidos.length === 0 ? (
            <p className="text-sm text-muted-foreground">Sin datos</p>
          ) : (
            <div className="space-y-3">
              {stats.productosMasVendidos.map((p, i) => (
                <div key={p.producto} className="flex items-center gap-3">
                  <span className="grid size-8 shrink-0 place-items-center rounded-lg bg-secondary text-sm font-bold text-primary">
                    {i + 1}
                  </span>
                  <div className="flex-1 min-w-0">
                    <p className="truncate font-medium">{p.producto}</p>
                    <div className="mt-1 h-2 w-full bg-secondary">
                      <div
                        className="h-2 bg-primary transition-all"
                        style={{
                          width: `${Math.min(
                           Math.max(...stats.productosMasVendidos.map((x) => x.cantidad), 0) === 0 ? 0 :
                             (p.cantidad / Math.max(...stats.productosMasVendidos.map((x) => x.cantidad), 0)) * 100,
                            100,
                          )}%`,
                        }}
                      />
                    </div>
                  </div>
                  <span className="shrink-0 text-sm font-semibold text-muted-foreground">
                    {p.cantidad} vendidos
                  </span>
                </div>
              ))}
            </div>
          )}
        </div>
      </div>

      <div className="grid gap-6 lg:grid-cols-2">
        <Ranking title="Sabores más vendidos" nota="Cuenta los gustos ya cargados: las ventas del mostrador con gustos pendientes se suman al cargarlos." items={rankingQuery.data?.topSabores ?? []} loading={rankingQuery.isLoading} error={rankingQuery.error} empty="No hubo ventas de sabores." />
        <Ranking title="Productos más vendidos (reporte)" items={rankingQuery.data?.topProductos ?? []} loading={rankingQuery.isLoading} error={rankingQuery.error} empty="No hubo ventas de productos." />
      </div>

      <section className="rounded-lg border border-border bg-card p-6">
        <div className="flex flex-wrap items-end justify-between gap-4">
          <div><h2 className="text-lg font-semibold">Reporte de ingresos</h2><p className="text-sm text-muted-foreground">Solo contabiliza pedidos entregados.</p></div>
           <div className="flex flex-wrap items-end gap-3"><div className="flex gap-1"><Button type="button" variant="outline" size="sm" onClick={() => setRange(0)}>Hoy</Button><Button type="button" variant="outline" size="sm" onClick={() => setRange(7)}>7 días</Button><Button type="button" variant="outline" size="sm" onClick={() => setRange(30)}>30 días</Button></div><label className="text-xs text-muted-foreground">Desde<input type="date" value={desde} onChange={(e) => setDesde(e.target.value)} className="mt-1 block h-9 rounded-lg border border-border bg-background px-2 text-sm text-foreground" /></label><label className="text-xs text-muted-foreground">Hasta<input type="date" value={hasta} onChange={(e) => setHasta(e.target.value)} className="mt-1 block h-9 rounded-lg border border-border bg-background px-2 text-sm text-foreground" /></label></div>
        </div>
        {desde > hasta ? <p className="mt-5 text-sm text-destructive">El inicio debe ser anterior al fin.</p> : reporteQuery.isLoading ? <Skeleton className="mt-5 h-24 w-full" /> : reporteQuery.error ? <p className="mt-5 text-sm text-destructive">No se pudo cargar el reporte: {reporteQuery.error.message}</p> : reporteQuery.data && reporteQuery.data.cantidadPedidos === 0 ? <p className="mt-5 text-sm text-muted-foreground">No hubo ventas entregadas en este período. Total: {formatPrice(0)}.</p> : reporteQuery.data ? <div className="mt-5 grid gap-3 sm:grid-cols-3"><StatsCard title="Ingresos" value={formatPrice(reporteQuery.data.totalIngresos)} icon={DollarSign} /><StatsCard title="Pedidos entregados" value={reporteQuery.data.cantidadPedidos} icon={Package} /><StatsCard title="Promedio por pedido" value={formatPrice(reporteQuery.data.promedio)} icon={DollarSign} /></div> : null}
      </section>

      <div className="rounded-lg border border-border bg-card p-6">
        <div className="mb-4 flex items-center justify-between">
          <h2 className="text-lg font-semibold">Ingresos por mes</h2>
          <Select value={String(meses)} onValueChange={(v) => setMeses(Number(v))}>
            <SelectTrigger className="h-8 w-32 text-xs">
              <SelectValue />
            </SelectTrigger>
            <SelectContent>
              {MESES_OPCIONES.map((op) => (
                <SelectItem key={op.value} value={String(op.value)}>{op.label}</SelectItem>
              ))}
            </SelectContent>
          </Select>
        </div>
        {loadingIngresos ? (
          <Skeleton className="h-72 w-full rounded-lg" />
        ) : chartData.length === 0 ? (
          <p className="text-sm text-muted-foreground">Sin datos de ingresos</p>
        ) : (
          <>
            <div className="h-72">
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={chartData} margin={{ top: 10, right: 10, left: -10, bottom: 5 }}>
                  <CartesianGrid strokeDasharray="3 3" stroke="var(--border)" />
                  <XAxis dataKey="mes" tick={{ fontSize: 12, fill: "var(--muted-foreground)" }} />
                  <YAxis
                    tick={{ fontSize: 12, fill: "var(--muted-foreground)" }}
                    tickFormatter={(v: number) => `$${(v / 1000).toFixed(0)}k`}
                  />
                  <Tooltip
                    formatter={(value: number) => formatPrice(value)}
                    labelFormatter={(label) => `Mes: ${label}`}
                    contentStyle={{
                      background: "var(--card)",
                      border: "1px solid var(--border)",
                      borderRadius: "0.5rem",
                      fontSize: "0.875rem",
                    }}
                  />
                  <Bar dataKey="total" fill="var(--primary)" radius={[4, 4, 0, 0]} />
                </BarChart>
              </ResponsiveContainer>
            </div>
            <div className="mt-4 space-y-2">
              {ingresosMensuales?.map((ing) => (
                <div key={ing.mes} className="flex items-center justify-between rounded-lg bg-secondary/30 px-4 py-2 text-sm">
                  <span className="font-medium">{formatMesLabel(ing.mes)}</span>
                  <div className="flex gap-4">
                    <span className="text-muted-foreground">{ing.cantidad} pedidos</span>
                    <span className="font-semibold">{formatPrice(ing.total)}</span>
                  </div>
                </div>
              ))}
            </div>
          </>
        )}
      </div>
    </div>
  );
}

function Ranking({ title, nota, items, loading, error, empty }: { title: string; nota?: string; items: { nombre: string; cantidadVendida: number }[]; loading: boolean; error: Error | null; empty: string }) {
  const chartData = items.slice(0, 8).map((item) => ({ ...item, label: item.nombre.length > 16 ? `${item.nombre.slice(0, 16)}…` : item.nombre }));
  return <section className="rounded-lg border border-border bg-card p-6"><h2 className="mb-1 text-lg font-semibold">{title}</h2>{nota && <p className="mb-3 text-xs text-muted-foreground">{nota}</p>}{!nota && <div className="mb-3" />}{loading ? <Skeleton className="h-48 w-full" /> : error ? <p className="text-sm text-destructive">No se pudo cargar: {error.message}</p> : items.length === 0 ? <p className="text-sm text-muted-foreground">{empty}</p> : <div className="h-56"><ResponsiveContainer width="100%" height="100%"><BarChart data={chartData} layout="vertical" margin={{ left: 8, right: 16 }}><CartesianGrid strokeDasharray="3 3" stroke="var(--border)" /><XAxis type="number" allowDecimals={false} tick={{ fontSize: 12, fill: "var(--muted-foreground)" }} /><YAxis type="category" dataKey="label" width={110} tick={{ fontSize: 11, fill: "var(--muted-foreground)" }} /><Tooltip contentStyle={{ background: "var(--card)", border: "1px solid var(--border)", borderRadius: "0.5rem" }} /><Bar dataKey="cantidadVendida" name="Vendidos" fill="var(--primary)" radius={[0, 4, 4, 0]} /></BarChart></ResponsiveContainer></div>}</section>;
}
