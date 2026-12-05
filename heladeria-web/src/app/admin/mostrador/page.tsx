"use client";

import { useCallback, useDeferredValue, useEffect, useMemo, useRef, useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { AlertCircle, CheckCircle2, Printer, Search, Store, X } from "lucide-react";
import { toast } from "sonner";
import { api } from "@/services/api";
import { useAuth } from "@/context/auth-context";
import { buildCartItem, formatPrice } from "@/lib/cart-utils";
import {
  agruparPorCategoria,
  metodoPagoLabel,
  necesitaElegirSabores,
  toVentaRequest,
  totalTicket,
  unidadesEnTicket,
} from "@/lib/mostrador-utils";
import type {
  AdicionalResponse,
  CartItem,
  MetodoPagoMostrador,
  PedidoResponse,
  ProductoResponse,
  SaborResponse,
} from "@/lib/types";
import { ProductPad } from "@/components/mostrador/ProductPad";
import { SaboresDialog } from "@/components/mostrador/SaboresDialog";
import { TicketPanel } from "@/components/mostrador/TicketPanel";
import { CobroDialog } from "@/components/mostrador/CobroDialog";
import { TicketImprimible } from "@/components/mostrador/TicketImprimible";
import { EmptyState } from "@/components/shared/EmptyState";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Skeleton } from "@/components/ui/skeleton";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";

const TICKET_KEY = "rumba-habana-mostrador";

/** Keyboard shortcuts of the main screen are ignored while a dialog or a text field has them. */
function atajoBloqueado(e: KeyboardEvent): boolean {
  if (document.querySelector('[role="dialog"], [role="alertdialog"]')) return true;
  const target = e.target as HTMLElement | null;
  return !!target?.closest("input, textarea, select, [contenteditable='true']");
}

export default function MostradorPage() {
  const { isReady, isAuthenticated } = useAuth();
  const queryClient = useQueryClient();

  const [items, setItems] = useState<CartItem[]>([]);
  const [productoSabores, setProductoSabores] = useState<ProductoResponse | null>(null);
  const [cobroOpen, setCobroOpen] = useState(false);
  const [ultimaVenta, setUltimaVenta] = useState<PedidoResponse | null>(null);
  const [mostrarExito, setMostrarExito] = useState(false);
  const [busqueda, setBusqueda] = useState("");
  const buscadorRef = useRef<HTMLInputElement>(null);
  const busquedaDiferida = useDeferredValue(busqueda);
  const enviando = useRef(false);

  // Keep the ticket across a page reload (per browser tab).
  useEffect(() => {
    try {
      const guardado = sessionStorage.getItem(TICKET_KEY);
      // eslint-disable-next-line react-hooks/set-state-in-effect
      if (guardado) setItems(JSON.parse(guardado));
    } catch { /* ignore */ }
  }, []);
  useEffect(() => {
    try {
      sessionStorage.setItem(TICKET_KEY, JSON.stringify(items));
    } catch { /* ignore */ }
  }, [items]);

  const enabled = isReady && isAuthenticated;
  // Stock changes with every sale (also online ones): keep it fresh on the counter.
  const frescos = { staleTime: 30_000, refetchOnWindowFocus: true } as const;
  const productosQuery = useQuery({ queryKey: ["mostrador-productos"], queryFn: () => api.productos.listar(), enabled, ...frescos });
  const saboresQuery = useQuery({ queryKey: ["sabores"], queryFn: api.sabores.listar, enabled, ...frescos });
  const adicionalesQuery = useQuery({ queryKey: ["adicionales"], queryFn: api.adicionales.listar, enabled });

  const grupos = useMemo(() => {
    const termino = busquedaDiferida.trim().toLowerCase();
    const productos = (productosQuery.data ?? []).filter((p) => !termino || p.nombre.toLowerCase().includes(termino));
    return agruparPorCategoria(productos);
  }, [productosQuery.data, busquedaDiferida]);
  const total = totalTicket(items);

  const disponible = useCallback(
    (idProducto: number) => {
      const producto = productosQuery.data?.find((p) => p.idProducto === idProducto);
      return (producto?.stockEnvases ?? 0) - unidadesEnTicket(items, idProducto);
    },
    [productosQuery.data, items],
  );
  const enTicket = useCallback((idProducto: number) => unidadesEnTicket(items, idProducto), [items]);

  const agregar = (product: ProductoResponse, cantidad: number, sabores: SaborResponse[], adicionales: AdicionalResponse[]) => {
    if (cantidad > disponible(product.idProducto)) {
      toast.error(`No hay stock suficiente de ${product.nombre}`);
      return;
    }
    const nuevo = buildCartItem(product, cantidad, sabores, adicionales);
    setItems((prev) =>
      prev.some((i) => i.id === nuevo.id)
        ? prev.map((i) => (i.id === nuevo.id ? { ...i, quantity: i.quantity + cantidad } : i))
        : [...prev, nuevo],
    );
  };

  const seleccionarProducto = (product: ProductoResponse) => {
    if (necesitaElegirSabores(product)) setProductoSabores(product);
    else agregar(product, 1, [], []);
  };

  const cambiarCantidad = (id: string, cantidad: number) => {
    const item = items.find((i) => i.id === id);
    if (!item) return;
    if (cantidad <= 0) {
      setItems((prev) => prev.filter((i) => i.id !== id));
      return;
    }
    if (cantidad > item.quantity && disponible(item.product.idProducto) <= 0) {
      toast.error(`No hay stock suficiente de ${item.product.nombre}`);
      return;
    }
    setItems((prev) => prev.map((i) => (i.id === id ? { ...i, quantity: cantidad } : i)));
  };

  const cancelarVenta = useCallback(() => {
    if (items.length === 0) return;
    const anterior = items;
    setItems([]);
    toast("Venta cancelada", { action: { label: "Deshacer", onClick: () => setItems(anterior) } });
  }, [items]);

  const venta = useMutation({
    mutationFn: ({ metodo, recibido }: { metodo: MetodoPagoMostrador; recibido?: number }) =>
      api.mostrador.registrarVenta(toVentaRequest(items, metodo, recibido)),
    onSuccess: (res) => {
      setItems([]);
      setCobroOpen(false);
      setUltimaVenta(res);
      setMostrarExito(true);
      queryClient.invalidateQueries({ queryKey: ["mostrador-productos"] });
      queryClient.invalidateQueries({ queryKey: ["sabores"] });
      queryClient.invalidateQueries({ queryKey: ["caja-resumen"] });
      queryClient.invalidateQueries({ queryKey: ["admin-orders"] });
    },
    onError: (err) => {
      toast.error(err instanceof Error ? err.message : "No se pudo registrar la venta");
      // Stock may have changed under us: refresh what is shown.
      queryClient.invalidateQueries({ queryKey: ["mostrador-productos"] });
    },
    onSettled: () => {
      enviando.current = false;
    },
  });

  const confirmarCobro = (metodo: MetodoPagoMostrador, recibido?: number) => {
    if (enviando.current) return; // double Enter / double click
    enviando.current = true;
    venta.mutate({ metodo, recibido });
  };

  // Main screen shortcuts: Enter charges, Esc cancels the sale.
  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if (atajoBloqueado(e)) return;
      if (e.key === "/") {
        e.preventDefault();
        buscadorRef.current?.focus();
      } else if (e.key === "Enter") {
        e.preventDefault();
        if (items.length > 0) setCobroOpen(true);
      } else if (e.key === "Escape" && items.length > 0) {
        e.preventDefault();
        cancelarVenta();
      }
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [items, cancelarVenta]);

  const cargando = productosQuery.isLoading || saboresQuery.isLoading;

  return (
    <div className="grid gap-6 lg:grid-cols-[minmax(0,1fr)_24rem]">
      <div className="space-y-5">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div>
            <h2 className="text-title">Venta en mostrador</h2>
            <p className="text-sm text-muted-foreground">
              Tocá los productos para armar el ticket. <kbd className="rounded bg-secondary px-1.5 text-xs">/</kbd> busca,{" "}
              <kbd className="rounded bg-secondary px-1.5 text-xs">Enter</kbd> cobra,{" "}
              <kbd className="rounded bg-secondary px-1.5 text-xs">Esc</kbd> cancela.
            </p>
          </div>
          {ultimaVenta && (
            <Button type="button" variant="outline" className="rounded-full" onClick={() => window.print()}>
              <Printer />
              Reimprimir último ticket
            </Button>
          )}
        </div>

        <div className="relative max-w-md">
          <Search className="pointer-events-none absolute left-4 top-1/2 size-4 -translate-y-1/2 text-muted-foreground" />
          <Input
            ref={buscadorRef}
            value={busqueda}
            onChange={(e) => setBusqueda(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === "Escape") {
                setBusqueda("");
                e.currentTarget.blur();
              } else if (e.key === "Enter") {
                // Quickest flow: "/" → type → Enter adds the first match.
                const primero = grupos[0]?.productos[0];
                if (primero && disponible(primero.idProducto) > 0) {
                  e.preventDefault();
                  e.stopPropagation();
                  seleccionarProducto(primero);
                  setBusqueda("");
                }
              }
            }}
            placeholder="Buscar producto…  ( / )"
            aria-label="Buscar producto"
            className="h-11 rounded-full pl-11 pr-10"
          />
          {busqueda && (
            <button
              type="button"
              onClick={() => { setBusqueda(""); buscadorRef.current?.focus(); }}
              aria-label="Limpiar búsqueda"
              className="absolute right-3 top-1/2 grid size-6 -translate-y-1/2 place-items-center rounded-full text-muted-foreground hover:bg-secondary"
            >
              <X className="size-4" />
            </button>
          )}
        </div>

        {cargando ? (
          <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 xl:grid-cols-4">
            {Array.from({ length: 8 }).map((_, i) => (
              <Skeleton key={i} className="h-28 rounded-2xl" />
            ))}
          </div>
        ) : productosQuery.error ? (
          <EmptyState icon={AlertCircle} title="No se pudieron cargar los productos" description={productosQuery.error.message} />
        ) : grupos.length === 0 ? (
          <EmptyState icon={Store} title={busqueda ? "Sin resultados" : "No hay productos disponibles"} description={busqueda ? "Probá con otro nombre." : "Revisá el stock y la disponibilidad de los productos."} />
        ) : (
          <ProductPad grupos={grupos} enTicket={enTicket} onSelect={seleccionarProducto} />
        )}
      </div>

      <div className="lg:sticky lg:top-6 lg:h-[calc(100dvh-8.5rem)]">
        <TicketPanel
          items={items}
          total={total}
          disponible={disponible}
          onCantidad={cambiarCantidad}
          onQuitar={(id) => setItems((prev) => prev.filter((i) => i.id !== id))}
          onCancelar={cancelarVenta}
          onCobrar={() => setCobroOpen(true)}
        />
      </div>

      <SaboresDialog
        product={productoSabores}
        sabores={saboresQuery.data ?? []}
        adicionales={adicionalesQuery.data ?? []}
        maxCantidad={productoSabores ? disponible(productoSabores.idProducto) : 0}
        onClose={() => setProductoSabores(null)}
        onConfirm={(product, cantidad, sabores, adicionales) => {
          agregar(product, cantidad, sabores, adicionales);
          setProductoSabores(null);
        }}
      />

      <CobroDialog
        open={cobroOpen}
        total={total}
        procesando={venta.isPending}
        onClose={() => setCobroOpen(false)}
        onConfirm={confirmarCobro}
      />

      <Dialog open={mostrarExito} onOpenChange={setMostrarExito}>
        {ultimaVenta && (
          <DialogContent
            className="max-w-md rounded-3xl bg-card text-center"
            onKeyDown={(e) => {
              if (e.key === "Enter") {
                e.preventDefault();
                setMostrarExito(false);
              }
            }}
          >
            <DialogHeader className="items-center text-center sm:text-center">
              <CheckCircle2 className="size-12 text-success" aria-hidden="true" />
              <DialogTitle className="font-display text-2xl">Venta registrada</DialogTitle>
              <DialogDescription>
                {formatPrice(ultimaVenta.total)} · {metodoPagoLabel(ultimaVenta.metodoPago)}
              </DialogDescription>
            </DialogHeader>
            {ultimaVenta.metodoPago === "efectivo" && ultimaVenta.vuelto != null && (
              <div className="rounded-2xl bg-secondary/50 px-4 py-4">
                <p className="text-sm font-semibold text-muted-foreground">Vuelto</p>
                <p className="font-display text-4xl font-semibold">{formatPrice(ultimaVenta.vuelto)}</p>
              </div>
            )}
            <DialogFooter className="gap-2 sm:justify-center">
              <Button type="button" variant="outline" className="rounded-full" onClick={() => window.print()}>
                <Printer />
                Imprimir ticket
              </Button>
              <Button type="button" className="rounded-full" onClick={() => setMostrarExito(false)}>
                Nueva venta
                <kbd className="ml-1 rounded bg-primary-foreground/15 px-1.5 text-xs">Enter</kbd>
              </Button>
            </DialogFooter>
          </DialogContent>
        )}
      </Dialog>

      {ultimaVenta && <TicketImprimible venta={ultimaVenta} />}
    </div>
  );
}
