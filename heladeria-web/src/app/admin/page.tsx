"use client";

import { useQuery } from "@tanstack/react-query";
import { useState } from "react";
import Link from "next/link";
import { AlertCircle } from "lucide-react";
import { BarChart, Bar, LabelList, XAxis, YAxis, CartesianGrid, Tooltip, ResponsiveContainer } from "recharts";
import { api } from "@/services/api";
import { formatPrice } from "@/lib/cart-utils";
import { fechaArgentina, rangoArgentina, tituloDelDia } from "@/lib/fechas";
import { formatBaldes } from "@/lib/stock-utils";
import { StatsCard } from "@/components/admin/StatsCard";
import { Skeleton } from "@/components/ui/skeleton";
import { EmptyState } from "@/components/shared/EmptyState";
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@/components/ui/select";
import { Button } from "@/components/ui/button";
import { useAuth } from "@/context/auth-context";
import type { CanalVenta, DashboardStatsResponse, ReporteIngresosResponse } from "@/lib/types";

const CANAL_OPCIONES: { value: "TODOS" | CanalVenta; label: string }[] = [
  { value: "TODOS", label: "Todos los canales" },
  { value: "ONLINE", label: "Online" },
  { value: "MOSTRADOR", label: "Mostrador" },
];

const MESES_OPCIONES = [3, 6, 9, 12];

const MESES_ES: Record<string, string> = {
  "01": "Ene", "02": "Feb", "03": "Mar", "04": "Abr",
  "05": "May", "06": "Jun", "07": "Jul", "08": "Ago",
  "09": "Sep", "10": "Oct", "11": "Nov", "12": "Dic",
};

const CLASE_FECHA = "mt-1 block h-9 w-full rounded-md border border-input bg-background px-2 text-sm text-foreground pointer-coarse:h-11 pointer-coarse:text-base";

function formatMesLabel(mes: string): string {
  const [year, month] = mes.split("-");
  return `${MESES_ES[month] ?? month} ${year.slice(2)}`;
}

const unDecimal = new Intl.NumberFormat("es-AR", { maximumFractionDigits: 1 });
/** "$ 2,4 mil", "$ 1,2 M": short enough for an axis, without repeating the same tick. */
const montoCorto = (v: number) =>
  v >= 1_000_000 ? `$\u00a0${unDecimal.format(v / 1_000_000)}\u00a0M` : v >= 1_000 ? `$\u00a0${unDecimal.format(v / 1_000)}\u00a0mil` : `$\u00a0${unDecimal.format(v)}`;

const contarEstados = (stats: DashboardStatsResponse, ...estados: string[]) =>
  stats.pedidosPorEstado.filter((e) => estados.includes(e.estado)).reduce((sum, e) => sum + e.cantidad, 0);

const plural = (n: number, uno: string, varios: string) => `${n} ${n === 1 ? uno : varios}`;

/** "12 entregados · 1 cancelado · 3 en curso": every order placed, by how it ended. */
function detallePedidos(r: ReporteIngresosResponse): string {
  const enCurso = r.cantidadPedidos - r.pedidosEntregados - r.pedidosCancelados;
  return [
    plural(r.pedidosEntregados, "entregado", "entregados"),
    plural(r.pedidosCancelados, "cancelado", "cancelados"),
    ...(enCurso > 0 ? [`${enCurso} en curso`] : []),
  ].map((parte) => parte.replace(" ", "\u00a0")).join(" · ");
}

/** Today first, then what needs someone, and at the end what is looked at once in a while. */
export default function AdminDashboard() {
  const { isReady, isAuthenticated } = useAuth();
  const enabled = isReady && isAuthenticated;
  const [meses, setMeses] = useState(6);
  const [filtroCanal, setFiltroCanal] = useState<"TODOS" | CanalVenta>("TODOS");
  const canal = filtroCanal === "TODOS" ? undefined : filtroCanal;
  const [desde, setDesde] = useState(() => fechaArgentina(30));
  const [hasta, setHasta] = useState(() => fechaArgentina());

  const { data: stats, isLoading, error } = useQuery({
    queryKey: ["admin-dashboard-stats", canal],
    queryFn: () => api.admin.dashboard.stats(canal),
    placeholderData: (previo) => previo,
    refetchInterval: 60_000,
    enabled,
  });
  const mensualesQuery = useQuery({
    queryKey: ["admin-ingresos-mensuales", meses, canal],
    queryFn: () => api.admin.dashboard.ingresosMensuales(meses, canal),
    enabled,
  });
  const reporteQuery = useQuery({
    queryKey: ["admin-reporte-ingresos", desde, hasta, canal],
    queryFn: () => api.reportes.ingresos(...rangoArgentina(desde, hasta), canal),
    enabled: enabled && !!desde && !!hasta && desde <= hasta,
  });
  // Sales and orders of the current till day (same channel filter).
  const hoyQuery = useQuery({
    queryKey: ["admin-kpi-hoy", canal],
    queryFn: () => api.reportes.ingresosDelDia(canal),
    refetchInterval: 60_000,
    enabled,
  });
  const gustosQuery = useQuery({
    queryKey: ["gustos-pendientes"],
    queryFn: api.mostrador.gustosPendientes,
    refetchInterval: 60_000,
    enabled,
  });
  const rankingQuery = useQuery({
    queryKey: ["admin-reporte-dashboard", canal],
    queryFn: () => api.reportes.dashboard(canal),
    enabled,
  });

  if (isLoading) {
    return (
      <div className="space-y-6">
        <div className="grid grid-cols-2 gap-3 md:grid-cols-3 xl:grid-cols-5">
          {Array.from({ length: 5 }).map((_, i) => <Skeleton key={i} className="h-28 w-full rounded-lg" />)}
        </div>
        <Skeleton className="h-64 w-full rounded-lg" />
      </div>
    );
  }

  if (error) {
    return <EmptyState icon={AlertCircle} title="Error al cargar estadísticas" description={error.message} />;
  }

  if (!stats) return null;

  const hoy = hoyQuery.data;
  const dia = hoy ? tituloDelDia(hoy.apertura, hoy.cierre) : { titulo: "Hoy", detalle: "" };
  const porAtender = contarEstados(stats, "PAGADO", "EN_PREPARACION");
  const sinPagar = contarEstados(stats, "PENDIENTE");
  const bajoMinimo = stats.saboresBajoMinimo ?? [];
  const sinGustos = gustosQuery.data?.length ?? 0;
  const chartData = (mensualesQuery.data ?? []).map((ing) => ({ mes: formatMesLabel(ing.mes), total: ing.total }));

  return (
    <div className="space-y-6">
      <section aria-labelledby="titulo-hoy" className="space-y-3">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div>
            <h2 id="titulo-hoy" className="text-lg font-semibold">{dia.titulo}</h2>
            {dia.detalle && <p className="text-sm text-muted-foreground">{dia.detalle}</p>}
          </div>
          <Select value={filtroCanal} onValueChange={(v) => setFiltroCanal(v as "TODOS" | CanalVenta)}>
            <SelectTrigger className="h-9 w-48 pointer-coarse:h-11" aria-label="Canal de venta"><SelectValue /></SelectTrigger>
            <SelectContent>
              {CANAL_OPCIONES.map((op) => <SelectItem key={op.value} value={op.value}>{op.label}</SelectItem>)}
            </SelectContent>
          </Select>
        </div>
        <div className="grid grid-cols-2 gap-3 md:grid-cols-3 xl:grid-cols-5">
          <StatsCard title="Vendido" value={hoy ? formatPrice(hoy.totalIngresos) : "—"} description={hoy && plural(hoy.cantidadVentas, "venta entregada", "ventas entregadas")} />
          <StatsCard title="Pedidos realizados" value={hoy ? hoy.cantidadPedidos : "—"} description={hoy && detallePedidos(hoy)} />
          <StatsCard title="Ticket promedio" value={hoy ? formatPrice(hoy.promedio) : "—"} description="Ventas entregadas" />
          <StatsCard
            title="Pedidos por atender"
            value={porAtender}
            description={sinPagar > 0 ? `${sinPagar} más sin pagar` : "Pagados o en preparación"}
            href="/admin/pedidos"
          />
          <StatsCard title="Ingresos del mes" value={formatPrice(stats.ingresosMes)} description="Pedidos entregados" />
        </div>
      </section>

      {(bajoMinimo.length > 0 || sinGustos > 0) && (
        <section aria-labelledby="titulo-resolver" className="rounded-lg border border-destructive/40 bg-card">
          <h2 id="titulo-resolver" className="px-4 pt-4 text-lg font-semibold">Para resolver</h2>
          <ul className="divide-y divide-border px-4 pb-1">
            {bajoMinimo.map((s) => (
              <li key={s.idSabor}>
                <Link href="/admin/sabores" className="flex min-h-11 flex-wrap items-center justify-between gap-x-4 py-2 text-sm underline-offset-4 hover:underline">
                  <span>
                    <strong className="font-semibold">{s.nombre}</strong>
                    <span className="text-destructive"> {s.disponible ? "bajo el mínimo" : "agotado"}</span>
                  </span>
                  <span className="tabular-nums text-muted-foreground">
                    Quedan {formatBaldes(s.stockGramos, s.gramosPorBalde)}, mínimo {formatBaldes(s.stockMinimoGramos, s.gramosPorBalde)}
                  </span>
                </Link>
              </li>
            ))}
            {sinGustos > 0 && (
              <li>
                <Link href="/admin/mostrador" className="flex min-h-11 items-center py-2 text-sm font-semibold underline-offset-4 hover:underline">
                  {plural(sinGustos, "producto vendido sin gustos cargados", "productos vendidos sin gustos cargados")}
                </Link>
              </li>
            )}
          </ul>
        </section>
      )}

      <div className="grid gap-4 md:grid-cols-2">
        <Ranking title="Productos más vendidos" items={rankingQuery.data?.topProductos ?? []} loading={rankingQuery.isLoading} error={rankingQuery.error} empty="Todavía no hubo ventas de productos." />
        <Ranking title="Sabores más vendidos" nota="Las ventas del mostrador cuentan cuando se cargan sus gustos." items={rankingQuery.data?.topSabores ?? []} loading={rankingQuery.isLoading} error={rankingQuery.error} empty="Todavía no hubo ventas de sabores." />
      </div>

      <section aria-labelledby="titulo-ingresos" className="rounded-lg border border-border bg-card p-4">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <h2 id="titulo-ingresos" className="text-lg font-semibold">Ingresos por mes</h2>
          <Select value={String(meses)} onValueChange={(v) => setMeses(Number(v))}>
            <SelectTrigger className="h-9 w-32 pointer-coarse:h-11" aria-label="Cantidad de meses"><SelectValue /></SelectTrigger>
            <SelectContent>
              {MESES_OPCIONES.map((n) => <SelectItem key={n} value={String(n)}>{n} meses</SelectItem>)}
            </SelectContent>
          </Select>
        </div>
        {mensualesQuery.isLoading ? (
          <Skeleton className="mt-4 h-56 w-full rounded-lg" />
        ) : mensualesQuery.error ? (
          <p className="mt-4 text-sm text-destructive">No se pudo cargar: {mensualesQuery.error.message}</p>
        ) : chartData.length === 0 ? (
          <p className="mt-4 text-sm text-muted-foreground">Sin datos de ingresos.</p>
        ) : (
          <div className="mt-4 h-56">
            <ResponsiveContainer width="100%" height="100%">
              <BarChart data={chartData} margin={{ top: 20, right: 4, left: 0, bottom: 0 }}>
                <CartesianGrid vertical={false} stroke="var(--border)" />
                <XAxis dataKey="mes" interval={meses <= 6 ? 0 : "preserveStartEnd"} tickLine={false} axisLine={false} tick={{ fontSize: 12, fill: "var(--muted-foreground)" }} />
                <YAxis width={64} tickCount={4} tickLine={false} axisLine={false} tick={{ fontSize: 12, fill: "var(--muted-foreground)" }} tickFormatter={montoCorto} />
                <Tooltip
                  cursor={{ fill: "var(--secondary)", opacity: 0.5 }}
                  formatter={(value: number) => [formatPrice(value), "Ingresos"]}
                  contentStyle={{ background: "var(--card)", border: "1px solid var(--border)", borderRadius: "0.5rem", fontSize: "0.875rem" }}
                />
                <Bar dataKey="total" fill="var(--primary)" radius={[4, 4, 0, 0]} maxBarSize={56} isAnimationActive={false}>
                  {meses <= 6 && <LabelList dataKey="total" position="top" formatter={(v: number) => (v > 0 ? montoCorto(v) : "")} style={{ fontSize: 12, fill: "var(--foreground)" }} />}
                </Bar>
              </BarChart>
            </ResponsiveContainer>
          </div>
        )}

        <div className="mt-5 border-t border-border pt-4">
          <h3 className="font-semibold">Consultar un período</h3>
          <p className="text-xs text-muted-foreground">Cada día va desde que se abre la caja hasta que se cierra, aunque pase la medianoche.</p>
          <div className="mt-3 flex flex-wrap items-end gap-3">
            <label className="min-w-36 flex-1 text-xs text-muted-foreground sm:flex-none">Desde
              <input type="date" value={desde} max={hasta} onChange={(e) => setDesde(e.target.value)} className={CLASE_FECHA} />
            </label>
            <label className="min-w-36 flex-1 text-xs text-muted-foreground sm:flex-none">Hasta
              <input type="date" value={hasta} min={desde} onChange={(e) => setHasta(e.target.value)} className={CLASE_FECHA} />
            </label>
            <div className="flex gap-1">
              {[7, 30].map((dias) => (
                <Button key={dias} type="button" variant="outline" onClick={() => { setDesde(fechaArgentina(dias)); setHasta(fechaArgentina()); }}>{dias} días</Button>
              ))}
            </div>
          </div>
          <div className="mt-4 text-sm" aria-live="polite">
            {desde > hasta ? (
              <p className="text-destructive">El inicio debe ser anterior al fin.</p>
            ) : reporteQuery.isLoading ? (
              <Skeleton className="h-8 w-64" />
            ) : reporteQuery.error ? (
              <p className="text-destructive">No se pudo cargar el reporte: {reporteQuery.error.message}</p>
            ) : reporteQuery.data && reporteQuery.data.cantidadPedidos === 0 && reporteQuery.data.cantidadVentas === 0 ? (
              <p className="text-muted-foreground">No hubo pedidos en este período.</p>
            ) : reporteQuery.data ? (
              <>
              <p className="flex flex-wrap items-baseline gap-x-3 gap-y-1">
                <span className="text-2xl font-semibold tabular-nums">{formatPrice(reporteQuery.data.totalIngresos)}</span>
                <span className="text-muted-foreground">
                  en {plural(reporteQuery.data.cantidadVentas, "venta entregada", "ventas entregadas")}, {formatPrice(reporteQuery.data.promedio)} en promedio
                </span>
              </p>
              <p className="mt-1 text-muted-foreground">
                {plural(reporteQuery.data.cantidadPedidos, "pedido realizado", "pedidos realizados")}: {detallePedidos(reporteQuery.data)}
              </p>
              </>
            ) : null}
          </div>
        </div>
      </section>
    </div>
  );
}

function Ranking({ title, nota, items, loading, error, empty }: { title: string; nota?: string; items: { nombre: string; cantidadVendida: number }[]; loading: boolean; error: Error | null; empty: string }) {
  const top = items.slice(0, 5);
  const mayor = Math.max(1, ...top.map((i) => i.cantidadVendida));
  return (
    <section className="rounded-lg border border-border bg-card p-4">
      <h2 className="text-lg font-semibold">{title}</h2>
      {nota && <p className="text-xs text-muted-foreground">{nota}</p>}
      {loading ? (
        <Skeleton className="mt-3 h-32 w-full" />
      ) : error ? (
        <p className="mt-3 text-sm text-destructive">No se pudo cargar: {error.message}</p>
      ) : top.length === 0 ? (
        <p className="mt-3 text-sm text-muted-foreground">{empty}</p>
      ) : (
        <ol className="mt-3 space-y-3">
          {top.map((item) => (
            <li key={item.nombre} className="text-sm">
              <div className="flex justify-between gap-3">
                <span className="truncate font-medium">{item.nombre}</span>
                <span className="shrink-0 tabular-nums text-muted-foreground">{item.cantidadVendida}</span>
              </div>
              <div aria-hidden="true" className="mt-1 h-1.5 rounded-sm bg-secondary">
                <div className="h-full rounded-sm bg-primary" style={{ width: `${(item.cantidadVendida / mayor) * 100}%` }} />
              </div>
            </li>
          ))}
        </ol>
      )}
    </section>
  );
}
