"use client";

import { useEffect, useState } from "react";
import Link from "next/link";
import { useParams } from "next/navigation";
import { useQuery } from "@tanstack/react-query";
import { ArrowLeft, Printer } from "lucide-react";
import { api } from "@/services/api";
import { useAuth } from "@/context/auth-context";
import { AuthGate } from "@/components/auth/AuthGate";
import { PageContainer } from "@/components/shared/PageContainer";
import { FacturaDocumento } from "@/components/facturacion/FacturaDocumento";
import { qrDeComprobante } from "@/components/facturacion/ImprimirFactura";
import { Button } from "@/components/ui/button";
import { Skeleton } from "@/components/ui/skeleton";
import type { ComprobanteResponse } from "@/lib/types";

/** The customer's invoice (and credit note, if the order was cancelled) as an A4 page to print or save as PDF. */
export default function FacturaClientePage() {
  const { id } = useParams<{ id: string }>();
  const idPedido = Number(id);
  const { isReady, isAuthenticated } = useAuth();
  const enabled = isReady && isAuthenticated && Number.isFinite(idPedido);

  const pedido = useQuery({ queryKey: ["orders", idPedido], queryFn: () => api.pedidos.obtener(idPedido), enabled });
  const comprobantes = useQuery({ queryKey: ["orders", idPedido, "comprobantes"], queryFn: () => api.pedidos.comprobantes(idPedido), enabled });
  const [qrs, setQrs] = useState<Record<number, string | null>>({});

  useEffect(() => {
    const lista = comprobantes.data ?? [];
    let vigente = true;
    Promise.all(lista.map(async (c: ComprobanteResponse) => [c.idComprobante, await qrDeComprobante(c)] as const))
      .then((pares) => vigente && setQrs(Object.fromEntries(pares)))
      .catch(() => { /* the receipt is still valid without the picture */ });
    return () => { vigente = false; };
  }, [comprobantes.data]);

  const cargando = pedido.isLoading || comprobantes.isLoading;

  return (
    <AuthGate customerOnly>
      {/* Only the invoice goes to paper. */}
      <style>{"@media print { header, footer, nav, .no-print { display: none !important; } body { background: #fff; } }"}</style>
      <PageContainer className="max-w-3xl space-y-4 py-8">
        <div className="no-print flex flex-wrap items-center justify-between gap-3">
          <Button asChild variant="ghost" size="sm">
            <Link href="/orders"><ArrowLeft /> Mis pedidos</Link>
          </Button>
          {(comprobantes.data?.length ?? 0) > 0 && (
            <Button size="sm" onClick={() => window.print()}>
              <Printer />
              Imprimir o guardar PDF
            </Button>
          )}
        </div>

        {cargando ? (
          <Skeleton className="h-96" />
        ) : !pedido.data || (comprobantes.data?.length ?? 0) === 0 ? (
          <p className="rounded-lg border border-border bg-card p-6 text-center text-sm text-muted-foreground">
            Este pedido todavía no tiene factura.
          </p>
        ) : (
          comprobantes.data!.map((c) => (
            <article key={c.idComprobante} className="break-after-page rounded-xl border border-border bg-card p-6 text-foreground">
              <FacturaDocumento comprobante={c} pedido={pedido.data!} qrDataUrl={qrs[c.idComprobante] ?? null} formato="a4" />
            </article>
          ))
        )}
      </PageContainer>
    </AuthGate>
  );
}
