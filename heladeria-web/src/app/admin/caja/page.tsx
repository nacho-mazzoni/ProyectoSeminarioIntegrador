"use client";

import { useState } from "react";
import Link from "next/link";
import { useQuery } from "@tanstack/react-query";
import { AlertCircle, Banknote, ReceiptText, Wallet } from "lucide-react";
import { api } from "@/services/api";
import { useAuth } from "@/context/auth-context";
import { formatPrice } from "@/lib/cart-utils";
import { metodoPagoLabel } from "@/lib/mostrador-utils";
import { StatsCard } from "@/components/admin/StatsCard";
import { EmptyState } from "@/components/shared/EmptyState";
import { Button } from "@/components/ui/button";
import { Skeleton } from "@/components/ui/skeleton";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/components/ui/table";

function hoyLocal(): string {
  const d = new Date();
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")}`;
}

/** Counter sales of a day with totals per payment method (cash to count, posnet, transfers). */
export default function CajaPage() {
  const { isReady, isAuthenticated } = useAuth();
  const [fecha, setFecha] = useState(hoyLocal);

  const { data, isLoading, error } = useQuery({
    queryKey: ["caja-resumen", fecha],
    queryFn: () => api.mostrador.resumen(fecha),
    enabled: isReady && isAuthenticated && !!fecha,
    refetchInterval: 60_000,
  });

  const efectivo = data?.porMedio.find((m) => m.metodoPago === "efectivo");

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <h2 className="font-display text-xl font-semibold">Caja del día</h2>
          <p className="text-sm text-muted-foreground">Ventas cobradas en el mostrador, por medio de pago.</p>
        </div>
        <label className="text-xs text-muted-foreground">
          Fecha
          <input
            type="date"
            value={fecha}
            max={hoyLocal()}
            onChange={(e) => setFecha(e.target.value)}
            className="mt-1 block h-9 rounded-lg border border-border bg-background px-2 text-sm text-foreground"
          />
        </label>
      </div>

      {isLoading ? (
        <div className="grid gap-4 sm:grid-cols-3">
          {Array.from({ length: 3 }).map((_, i) => <Skeleton key={i} className="h-28 rounded-2xl" />)}
        </div>
      ) : error ? (
        <EmptyState icon={AlertCircle} title="No se pudo cargar la caja" description={error.message} />
      ) : data ? (
        <>
          <div className="grid gap-4 sm:grid-cols-3">
            <StatsCard title="Total vendido" value={formatPrice(data.total)} icon={Wallet} />
            <StatsCard title="Ventas" value={data.cantidadVentas} icon={ReceiptText} />
            <StatsCard
              title="Efectivo en caja"
              value={formatPrice(efectivo?.total ?? 0)}
              icon={Banknote}
              description="Cobrado en efectivo (sin fondo inicial)"
            />
          </div>

          <section className="rounded-2xl border border-border bg-card p-6 shadow-soft">
            <h3 className="mb-4 font-display text-lg font-semibold">Por medio de pago</h3>
            <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
              {data.porMedio.map((m) => (
                <div key={m.metodoPago} className="rounded-xl bg-secondary/40 px-4 py-3">
                  <p className="text-sm text-muted-foreground">{metodoPagoLabel(m.metodoPago)}</p>
                  <p className="font-display text-xl font-semibold">{formatPrice(m.total)}</p>
                  <p className="text-xs text-muted-foreground">
                    {m.cantidad} {m.cantidad === 1 ? "venta" : "ventas"}
                  </p>
                </div>
              ))}
            </div>
          </section>

          <section className="rounded-2xl border border-border bg-card shadow-soft">
            {data.ventas.length === 0 ? (
              <div className="py-10">
                <EmptyState
                  icon={ReceiptText}
                  title="Sin ventas"
                  description="No hubo ventas en el mostrador en esta fecha."
                  action={
                    <Button asChild className="rounded-full">
                      <Link href="/admin/mostrador">Ir al mostrador</Link>
                    </Button>
                  }
                />
              </div>
            ) : (
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead>Hora</TableHead>
                    <TableHead>Ticket</TableHead>
                    <TableHead>Productos</TableHead>
                    <TableHead>Medio</TableHead>
                    <TableHead>Atendió</TableHead>
                    <TableHead className="text-right">Total</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {data.ventas.map((v) => (
                    <TableRow key={v.idPedido}>
                      <TableCell className="text-sm text-muted-foreground">
                        {new Date(v.fecha).toLocaleTimeString("es-AR", { hour: "2-digit", minute: "2-digit" })}
                      </TableCell>
                      <TableCell>
                        <Link href={`/admin/pedidos/${v.idPedido}`} className="text-sm font-medium hover:underline">
                          {v.numeroSeguimiento ?? `#${v.idPedido}`}
                        </Link>
                      </TableCell>
                      <TableCell className="max-w-72 truncate text-sm">
                        {v.detalles.map((d) => `${d.cantidad} × ${d.producto}`).join(", ")}
                      </TableCell>
                      <TableCell className="text-sm">{metodoPagoLabel(v.metodoPago)}</TableCell>
                      <TableCell className="text-sm text-muted-foreground">{v.vendedor ?? "—"}</TableCell>
                      <TableCell className="text-right font-semibold">{formatPrice(v.total)}</TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            )}
          </section>
        </>
      ) : null}
    </div>
  );
}
