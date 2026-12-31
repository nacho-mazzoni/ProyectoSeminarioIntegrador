"use client";

import Link from "next/link";
import { useQuery } from "@tanstack/react-query";
import { useEffect, useState } from "react";
import { Package, ShieldAlert } from "lucide-react";
import { api } from "@/services/api";
import { AuthGate } from "@/components/auth/AuthGate";
import { PageContainer } from "@/components/shared/PageContainer";
import { OrderCard } from "@/components/orders/OrderCard";
import { AvisosClienteCard } from "@/components/orders/AvisosClienteCard";
import { useMisPedidosEnVivo } from "@/hooks/use-mis-pedidos-en-vivo";
import { pedidoActivo } from "@/lib/avisos-cliente";
import { esperaTransferencia } from "@/lib/pedidos-utils";
import { EmptyState } from "@/components/shared/EmptyState";
import { Rumbin } from "@/components/brand/Rumbin";
import { Button } from "@/components/ui/button";
import { Skeleton } from "@/components/ui/skeleton";
import { useAuth } from "@/context/auth-context";
import { formatPrice } from "@/lib/cart-utils";
import { leerUltimoPedido, olvidarUltimoPedido, resultadoDelPago, type UltimoPedido } from "@/lib/ultimo-pedido";

export default function OrdersPage() {
  const { user, isAuthenticated, isReady } = useAuth();
  const isStaff = user?.rol === "ADMINISTRADOR" || user?.rol === "CAJERO";
  const [lastOrder, setLastOrder] = useState<UltimoPedido | null>(null);
  useEffect(() => {
    // La lectura ocurre solo en cliente para evitar diferencias de hidratación.
    // eslint-disable-next-line react-hooks/set-state-in-effect
    setLastOrder(leerUltimoPedido());
  }, []);
  const habilitado = isReady && isAuthenticated && !isStaff;
  const conectado = useMisPedidosEnVivo(habilitado);
  const { data: orders = [], isLoading, error } = useQuery({
    queryKey: ["orders"],
    queryFn: api.pedidos.listar,
    enabled: habilitado,
    // Backup of the live stream: every 30 s, only while an order is still moving.
    refetchInterval: (q) => (q.state.data?.some(pedidoActivo) ? 30_000 : false),
  });
  const activo = orders.find(pedidoActivo);
  // The saved copy is from before paying: the live order says whether the payment went through.
  const lastOrderVivo = orders.find((o) => o.idPedido === lastOrder?.order.idPedido);
  const pagoPendiente = !!lastOrder?.paymentPending && (!lastOrderVivo || resultadoDelPago(lastOrderVivo) !== "pagado");

  const faltaTransferir = !!lastOrder && esperaTransferencia(lastOrderVivo ?? lastOrder.order);
  const titulo = faltaTransferir ? "¡Registramos tu pedido!"
    : pagoPendiente ? "Pedido creado, pago pendiente" : "¡Listo, ya estamos con tu pedido!";
  // A transfer order that was cancelled has nothing to confirm: its card already says so.
  const mostrarConfirmacion = !!lastOrder && (lastOrder.paymentPending || !lastOrderVivo || resultadoDelPago(lastOrderVivo) !== "fallido");

  if (isStaff) {
    return (
      <PageContainer className="py-16">
        <div className="mx-auto max-w-md space-y-4 text-center">
          <ShieldAlert className="mx-auto size-12 text-muted-foreground" />
          <h1 className="text-2xl font-semibold">Acceso denegado</h1>
          <p className="text-muted-foreground">El historial de pedidos no está disponible para usuarios del panel.</p>
          <Button asChild className="rounded-full"><Link href="/admin">Ir al panel</Link></Button>
        </div>
      </PageContainer>
    );
  }

  return (
    <AuthGate customerOnly>
      <PageContainer className="py-10">
        <h1 className="text-headline">Mis pedidos</h1>
        <p className="mt-2 text-muted-foreground">Seguí y revisá tus pedidos recientes.</p>
        {lastOrder && mostrarConfirmacion && <div className="mt-6 flex items-center gap-5 rounded-2xl border border-primary/30 bg-card p-5 shadow-soft">
          {!pagoPendiente && !faltaTransferir && <Rumbin pose="festejando" alto={104} alt="Rumbín festeja tu pedido" className="hidden h-[104px] w-auto shrink-0 sm:block" />}
          <div>
          <p className="font-display text-lg font-semibold">{titulo}</p>
          <p className="mt-1 text-sm text-muted-foreground">Pedido #{lastOrder.order.idPedido} · Seguimiento: <strong className="text-foreground">{lastOrder.order.numeroSeguimiento ?? `RH-${lastOrder.order.idPedido}`}</strong> · {formatPrice(lastOrder.order.total)}</p>
          {faltaTransferir && !(lastOrderVivo ?? lastOrder.order).transferenciaAvisadaEn && <p className="mt-2 text-sm text-muted-foreground">Falta que transfieras y nos avises con el botón “Ya transferí”. Los datos están abajo, en tu pedido.</p>}
          {pagoPendiente && <p className="mt-2 text-sm text-muted-foreground">Si Mercado Pago rechazó el pago, podés reintentarlo abajo, en tu pedido. Si no se paga, se cancela solo en unos minutos.</p>}
          <button type="button" className="mt-3 text-sm font-medium text-primary underline" onClick={() => { olvidarUltimoPedido(); setLastOrder(null); }}>Cerrar confirmación</button>
          </div>
        </div>}

        {orders.length > 0 && <AvisosClienteCard conectado={conectado} pedidoActivo={activo?.idPedido} />}

        <div className="mt-8 grid gap-5 md:grid-cols-2">
           {isLoading ? (
            Array.from({ length: 2 }).map((_, i) => (
              <Skeleton key={i} className="h-52 w-full rounded-3xl" />
            ))
           ) : error ? (
             <div className="md:col-span-2"><EmptyState icon={Package} title="No pudimos cargar tus pedidos" description={error.message} /></div>
           ) : orders.length === 0 ? (
            <div className="md:col-span-2">
              <EmptyState
                icon={Package}
                rumbin="pensando"
                title="Todavía no hay pedidos"
                description="Cuando hagas tu primer pedido, lo vas a ver acá."
                action={
                  <Button asChild className="rounded-full">
                    <Link href="/catalog">Empezar a pedir</Link>
                  </Button>
                }
              />
            </div>
          ) : (
            orders.map((order) => <OrderCard key={order.idPedido} order={order} />)
          )}
        </div>
      </PageContainer>
    </AuthGate>
  );
}
