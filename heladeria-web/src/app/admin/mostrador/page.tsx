"use client";

import { useCallback, useDeferredValue, useEffect, useMemo, useRef, useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { AlertCircle, CheckCircle2, History, IceCreamCone, Printer, Search, Store, Wallet, X } from "lucide-react";
import Link from "next/link";
import { toast } from "sonner";
import { api } from "@/services/api";
import { useAuth } from "@/context/auth-context";
import { AVISO_ADICIONALES, buildAdicionalItem, formatPrice, maximoLinea, nombreLinea, puedeLlevarAdicionales, quitarAdicionalesSueltos, separarAdicionales, type AdicionalElegido } from "@/lib/cart-utils";
import {
  agruparPorCategoria,
  buildItemMostrador,
  metodoPagoLabel,
  necesitaElegirBochas,
  toVentaRequest,
  totalTicket,
  unidadesEnTicket,
} from "@/lib/mostrador-utils";
import type { AdicionalResponse, CartItem, MetodoPagoMostrador, PedidoResponse, ProductoResponse, ReceptorRequest } from "@/lib/types";
import { cn } from "@/lib/utils";
import { FACTURACION_LABELS } from "@/lib/facturacion-utils";
import { AperturaCaja } from "@/components/caja/AperturaCaja";
import { ProductPad } from "@/components/mostrador/ProductPad";
import { BochasDialog } from "@/components/mostrador/BochasDialog";
import { GustosSheet } from "@/components/mostrador/GustosSheet";
import { UltimasVentasSheet } from "@/components/mostrador/UltimasVentasSheet";
import { TicketPanel } from "@/components/mostrador/TicketPanel";
import { CobroDialog } from "@/components/mostrador/CobroDialog";
import { TicketImprimible } from "@/components/mostrador/TicketImprimible";
import { FacturaVentaEstado } from "@/components/facturacion/FacturaVentaEstado";
import { useImprimirFactura } from "@/components/facturacion/ImprimirFactura";
import { EmptyState } from "@/components/shared/EmptyState";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Skeleton } from "@/components/ui/skeleton";
import { Sheet, SheetContent, SheetDescription, SheetTitle } from "@/components/ui/sheet";
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from "@/components/ui/dialog";

const TICKET_KEY = "rumba-habana-mostrador";
const AUTOIMPRIMIR_KEY = "rumba-habana-autoimprimir";
const MEDIA_HORA = 30 * 60 * 1000;
const MAX_DESHACER = 30;

const etiquetaFacturacion = (v: PedidoResponse) => (v.facturacion ? FACTURACION_LABELS[v.facturacion] : "");

/** Keyboard shortcuts of the main screen are ignored while a dialog or a text field has them. */
function atajoBloqueado(e: KeyboardEvent): boolean {
  // Already used by a dialog: the Esc that closes it must not cancel the sale too.
  if (e.defaultPrevented) return true;
  if (document.querySelector('[role="dialog"], [role="alertdialog"]')) return true;
  const target = e.target as HTMLElement | null;
  return !!target?.closest("input, textarea, select, [contenteditable='true']");
}

/**
 * Register (POS). Layout: category tabs + product tiles on the left, the ticket with a huge total on the
 * right, no page scroll (tablets included). On a phone the ticket opens from a fixed bar with the total.
 * Keys: "/" search, F1-F8 categories, 1-9 quantity of the last line, +/- adjust,
 * Backspace removes it, Ctrl+Z undoes, Enter charges, Esc cancels. Flavours are NOT chosen here: the
 * customer picks them after paying and the cashier loads them from "Gustos".
 */
export default function MostradorPage() {
  const { isReady, isAuthenticated, user } = useAuth();
  const queryClient = useQueryClient();

  const [items, setItemsState] = useState<CartItem[]>([]);
  const itemsRef = useRef<CartItem[]>([]);
  const historial = useRef<CartItem[][]>([]);
  const [puedeDeshacer, setPuedeDeshacer] = useState(false);

  const [productoConfig, setProductoConfig] = useState<ProductoResponse | null>(null);
  const [cobroOpen, setCobroOpen] = useState(false);
  const [ticketOpen, setTicketOpen] = useState(false);
  const [gustosOpen, setGustosOpen] = useState(false);
  const [ventasOpen, setVentasOpen] = useState(false);
  const [mostrarExito, setMostrarExito] = useState<PedidoResponse | null>(null);
  const [autoImprimir, setAutoImprimir] = useState(false);
  const autoImprimirRef = useRef(false);
  const [busqueda, setBusqueda] = useState("");
  const [categoria, setCategoria] = useState<number | "todas">("todas");
  const buscadorRef = useRef<HTMLInputElement>(null);
  const busquedaDiferida = useDeferredValue(busqueda);
  const enviando = useRef(false);

  /** Every change of the ticket goes through here so it can be undone. */
  const actualizar = useCallback((fn: (prev: CartItem[]) => CartItem[], conHistorial = true) => {
    const prev = itemsRef.current;
    const pedido = fn(prev);
    const next = quitarAdicionalesSueltos(pedido);
    if (next !== pedido) toast.info(`También se quitaron los adicionales. ${AVISO_ADICIONALES}.`);
    if (next === prev) return;
    if (conHistorial) {
      historial.current.push(prev);
      if (historial.current.length > MAX_DESHACER) historial.current.shift();
    }
    itemsRef.current = next;
    setItemsState(next);
    setPuedeDeshacer(historial.current.length > 0);
  }, []);

  const deshacer = useCallback(() => {
    const anterior = historial.current.pop();
    if (!anterior) return;
    itemsRef.current = anterior;
    setItemsState(anterior);
    setPuedeDeshacer(historial.current.length > 0);
  }, []);

  // Keep the ticket across a page reload (per browser tab) and the print preference.
  useEffect(() => {
    try {
      const guardado = sessionStorage.getItem(TICKET_KEY);
      if (guardado) {
        const recuperado = quitarAdicionalesSueltos(separarAdicionales(JSON.parse(guardado)));
        itemsRef.current = recuperado;
        // eslint-disable-next-line react-hooks/set-state-in-effect
        setItemsState(recuperado);
      }
      const auto = localStorage.getItem(AUTOIMPRIMIR_KEY) === "1";
      autoImprimirRef.current = auto;
      setAutoImprimir(auto);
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
  const adicionalesQuery = useQuery({ queryKey: ["adicionales"], queryFn: api.adicionales.listar, enabled });
  // Selling needs an open cash shift; the chip shows how much cash should be in the drawer.
  const turnoQuery = useQuery({ queryKey: ["turno-actual"], queryFn: api.caja.turnoActual, enabled, refetchInterval: 60_000, staleTime: 10_000 });
  const turno = turnoQuery.data ?? null;
  // Flavours of counter sales are loaded after the sale: keep the pending count fresh.
  const gustosQuery = useQuery({
    queryKey: ["gustos-pendientes"],
    queryFn: api.mostrador.gustosPendientes,
    enabled,
    refetchInterval: 30_000,
    staleTime: 10_000,
  });
  const gustosPendientes = gustosQuery.data ?? [];
  // Clock in state (updated every minute) so the render stays pure.
  const [ahora, setAhora] = useState(() => Date.now());
  useEffect(() => {
    const id = setInterval(() => setAhora(Date.now()), 60_000);
    return () => clearInterval(id);
  }, []);
  const gustosViejos = gustosPendientes.filter((g) => ahora - new Date(g.fecha).getTime() > MEDIA_HORA).length;

  const todosLosGrupos = useMemo(() => agruparPorCategoria(productosQuery.data ?? []), [productosQuery.data]);
  const grupos = useMemo(() => {
    const termino = busquedaDiferida.trim().toLowerCase();
    if (termino) {
      return agruparPorCategoria((productosQuery.data ?? []).filter((p) => p.nombre.toLowerCase().includes(termino)));
    }
    return categoria === "todas" ? todosLosGrupos : todosLosGrupos.filter((g) => g.categoria.idCategoria === categoria);
  }, [productosQuery.data, busquedaDiferida, categoria, todosLosGrupos]);
  // Offered in the "all" tab or the search.
  const adicionales = useMemo(() => {
    const termino = busquedaDiferida.trim().toLowerCase();
    if (!termino && categoria !== "todas") return [];
    return (adicionalesQuery.data ?? []).filter((a) => a.disponible && a.nombre.toLowerCase().includes(termino));
  }, [adicionalesQuery.data, busquedaDiferida, categoria]);
  const total = totalTicket(items);

  const disponible = useCallback(
    (idProducto: number) => {
      const producto = productosQuery.data?.find((p) => p.idProducto === idProducto);
      return (producto?.stockEnvases ?? 0) - unidadesEnTicket(items, idProducto);
    },
    [productosQuery.data, items],
  );
  const enTicket = useCallback((idProducto: number) => unidadesEnTicket(items, idProducto), [items]);

  /** The lines go to the end: the last one becomes the one the number keys edit. */
  const agregarLineas = useCallback(
    (nuevas: CartItem[]) =>
      actualizar((prev) =>
        nuevas.reduce((lineas, nueva) => {
          const existente = lineas.find((i) => i.id === nueva.id);
          return existente
            ? [...lineas.filter((i) => i.id !== nueva.id), { ...existente, quantity: Math.min(maximoLinea(nueva), existente.quantity + nueva.quantity) }]
            : [...lineas, nueva];
        }, prev),
      ),
    [actualizar],
  );
  const agregarAdicional = (adicional: AdicionalResponse) => {
    if (puedeLlevarAdicionales(itemsRef.current)) agregarLineas([buildAdicionalItem(adicional, 1)]);
    else toast.error(AVISO_ADICIONALES);
  };

  const agregar = useCallback(
    (product: ProductoResponse, cantidad: number, bochas: number | undefined, adicionales: AdicionalElegido[]) => {
      const usado = unidadesEnTicket(itemsRef.current, product.idProducto);
      if (cantidad > product.stockEnvases - usado) {
        toast.error(`No hay stock suficiente de ${product.nombre}`);
        return;
      }
      agregarLineas([
        buildItemMostrador(product, cantidad, bochas),
        ...adicionales.map((e) => buildAdicionalItem(e.adicional, e.cantidad)),
      ]);
    },
    [agregarLineas],
  );

  const cambiarCantidad = useCallback(
    (id: string, cantidad: number) => {
      const item = itemsRef.current.find((i) => i.id === id);
      if (!item) return;
      if (cantidad <= 0) {
        actualizar((prev) => prev.filter((i) => i.id !== id));
        return;
      }
      const usado = item.product ? unidadesEnTicket(itemsRef.current, item.product.idProducto) : item.quantity;
      if (cantidad > item.quantity && cantidad - item.quantity > maximoLinea(item) - usado) {
        toast.error(item.product ? `No hay stock suficiente de ${nombreLinea(item)}` : `Hasta ${maximoLinea(item)} unidades de ${nombreLinea(item)}`);
        return;
      }
      actualizar((prev) => prev.map((i) => (i.id === id ? { ...i, quantity: cantidad } : i)));
    },
    [actualizar],
  );

  const quitar = useCallback((id: string) => actualizar((prev) => prev.filter((i) => i.id !== id)), [actualizar]);

  const cancelarVenta = useCallback(() => {
    if (itemsRef.current.length === 0) return;
    actualizar(() => []);
    toast("Venta cancelada", { action: { label: "Deshacer", onClick: deshacer } });
  }, [actualizar, deshacer]);

  const agregarRapido = (product: ProductoResponse, bochas?: number) => agregar(product, 1, bochas, []);

  const venta = useMutation({
    mutationFn: ({ metodo, facturar, recibido, receptor }: { metodo: MetodoPagoMostrador; facturar: boolean; recibido?: number; receptor?: ReceptorRequest }) =>
      api.mostrador.registrarVenta(toVentaRequest(itemsRef.current, metodo, facturar, recibido, receptor)),
    onSuccess: (res) => {
      historial.current = [];
      itemsRef.current = [];
      setItemsState([]);
      setPuedeDeshacer(false);
      setCobroOpen(false);
      // An invoiced sale prints its invoice only when the cashier says so (in the dialog below).
      if (autoImprimirRef.current && res.facturacion !== "SOLICITADA") imprimir(res);
      queryClient.invalidateQueries({ queryKey: ["mostrador-productos"] });
      queryClient.invalidateQueries({ queryKey: ["gustos-pendientes"] });
      queryClient.invalidateQueries({ queryKey: ["caja-resumen"] });
      queryClient.invalidateQueries({ queryKey: ["turno-actual"] });
      queryClient.invalidateQueries({ queryKey: ["admin-orders"] });
      if ((res.metodoPago === "efectivo" && res.vuelto != null && res.vuelto > 0) || res.facturacion === "SOLICITADA") {
        setMostrarExito(res);
      } else {
        toast.success(`Venta registrada · ${formatPrice(res.total)} · ${metodoPagoLabel(res.metodoPago)} · ${etiquetaFacturacion(res)}`);
      }
    },
    onError: (err) => {
      toast.error(err instanceof Error ? err.message : "No se pudo registrar la venta");
      // Stock may have changed under us: refresh what is shown.
      queryClient.invalidateQueries({ queryKey: ["mostrador-productos"] });
      queryClient.invalidateQueries({ queryKey: ["turno-actual"] });
    },
    onSettled: () => {
      enviando.current = false;
    },
  });

  const confirmarCobro = (metodo: MetodoPagoMostrador, facturar: boolean, recibido?: number, receptor?: ReceptorRequest) => {
    if (enviando.current) return; // double Enter / double click
    enviando.current = true;
    venta.mutate({ metodo, facturar, recibido, receptor });
  };
  const factura = useImprimirFactura();

  // Printing: the receipt is mounted first (hidden on screen) and printed once it is in the DOM.
  const [pedidoImprimir, setPedidoImprimir] = useState<{ venta: PedidoResponse; n: number } | null>(null);
  useEffect(() => {
    if (!pedidoImprimir) return;
    const id = setTimeout(() => window.print(), 150);
    // Unmounted after printing, so printing an invoice later never includes this ticket.
    const listo = () => setPedidoImprimir(null);
    window.addEventListener("afterprint", listo);
    return () => {
      clearTimeout(id);
      window.removeEventListener("afterprint", listo);
    };
  }, [pedidoImprimir]);
  const imprimir = useCallback((v: PedidoResponse) => setPedidoImprimir((prev) => ({ venta: v, n: (prev?.n ?? 0) + 1 })), []);

  const alternarAutoImprimir = () =>
    setAutoImprimir((prev) => {
      try { localStorage.setItem(AUTOIMPRIMIR_KEY, prev ? "0" : "1"); } catch { /* ignore */ }
      autoImprimirRef.current = !prev;
      return !prev;
    });

  // Main screen shortcuts.
  const pestanias = useMemo<(number | "todas")[]>(
    () => ["todas", ...todosLosGrupos.map((g) => g.categoria.idCategoria)],
    [todosLosGrupos],
  );
  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === "z") {
        if (atajoBloqueado(e)) return;
        e.preventDefault();
        deshacer();
        return;
      }
      if (e.ctrlKey || e.metaKey || e.altKey) return;
      if (/^F[1-8]$/.test(e.key) && !document.querySelector('[role="dialog"], [role="alertdialog"]')) {
        const destino = pestanias[Number(e.key.slice(1)) - 1];
        if (destino !== undefined) {
          e.preventDefault();
          setCategoria(destino);
          setBusqueda("");
        }
        return;
      }
      if (atajoBloqueado(e)) return;
      const ultimo = itemsRef.current[itemsRef.current.length - 1];
      if (e.key === "/") {
        e.preventDefault();
        buscadorRef.current?.focus();
      } else if (e.key === "Enter") {
        e.preventDefault();
        if (itemsRef.current.length > 0) setCobroOpen(true);
      } else if (e.key === "Escape" && itemsRef.current.length > 0) {
        e.preventDefault();
        cancelarVenta();
      } else if (ultimo && /^[1-9]$/.test(e.key)) {
        e.preventDefault();
        cambiarCantidad(ultimo.id, Number(e.key));
      } else if (ultimo && (e.key === "+" || e.key === "=")) {
        e.preventDefault();
        cambiarCantidad(ultimo.id, ultimo.quantity + 1);
      } else if (ultimo && (e.key === "-" || e.key === "_")) {
        e.preventDefault();
        cambiarCantidad(ultimo.id, ultimo.quantity - 1);
      } else if (ultimo && (e.key === "Backspace" || e.key === "Delete")) {
        e.preventDefault();
        quitar(ultimo.id);
      }
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [pestanias, deshacer, cancelarVenta, cambiarCantidad, quitar]);

  // Closed cash register: nothing can be sold until a shift is opened (the server enforces it too).
  if (turnoQuery.isSuccess && !turno) return <AperturaCaja />;

  const cargando = productosQuery.isLoading;
  const buscando = busqueda.trim() !== "";
  const unidades = items.reduce((sum, i) => sum + i.quantity, 0);
  // Top bar + page padding: the cashier's bar has two rows below 1024 px (see CajeroBar).
  const alto = user?.rol === "CAJERO"
    ? "md:h-[calc(100dvh-8.5rem-var(--alto-aviso,0px))] lg:h-[calc(100dvh-5.5rem-var(--alto-aviso,0px))]"
    : "md:h-[calc(100dvh-5rem-var(--alto-aviso,0px))] lg:h-[calc(100dvh-5.5rem-var(--alto-aviso,0px))]";
  const cobrar = () => { setTicketOpen(false); setCobroOpen(true); };
  const ticket = {
    items, total, puedeDeshacer,
    disponible: (item: CartItem) => (item.product ? disponible(item.product.idProducto) : maximoLinea(item) - item.quantity),
    onCantidad: cambiarCantidad,
    onQuitar: quitar,
    onCancelar: () => { setTicketOpen(false); cancelarVenta(); },
    onCobrar: cobrar,
    onDeshacer: deshacer,
  };

  return (
    <div className={cn("grid gap-3 max-md:pb-20 md:grid-cols-[minmax(0,1fr)_18rem] lg:grid-cols-[minmax(0,1fr)_20rem] xl:grid-cols-[minmax(0,1fr)_26rem]", alto)}>
      <section className="@container flex min-h-0 min-w-0 flex-col gap-3" aria-label="Productos">
        <div className="flex flex-wrap items-center gap-2">
          <div className="relative min-w-40 flex-1 @2xl:max-w-sm">
            <Search className="pointer-events-none absolute left-3 top-1/2 size-4 -translate-y-1/2 text-muted-foreground" />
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
                    if (necesitaElegirBochas(primero)) setProductoConfig(primero);
                    else agregar(primero, 1, undefined, []);
                    setBusqueda("");
                  } else if (!primero && adicionales.length > 0) {
                    e.preventDefault();
                    e.stopPropagation();
                    agregarAdicional(adicionales[0]);
                    setBusqueda("");
                  }
                }
              }}
              placeholder="Buscar producto…  ( / )"
              aria-label="Buscar producto"
              className="h-10 pl-9 pr-9 pointer-coarse:h-11"
            />
            {busqueda && (
              <button
                type="button"
                onClick={() => { setBusqueda(""); buscadorRef.current?.focus(); }}
                aria-label="Limpiar búsqueda"
                className="absolute right-2 top-1/2 grid size-6 -translate-y-1/2 place-items-center rounded text-muted-foreground hover:bg-secondary"
              >
                <X className="size-4" />
              </button>
            )}
          </div>

          <div className="ml-auto flex flex-wrap items-center gap-2">
            {turno && (
              <Button asChild variant="outline" title="Ir a la caja: retiros y cierre">
                <Link href="/admin/caja">
                  <Wallet />
                  <span className="@max-4xl:sr-only">En caja</span>
                  <span className="font-semibold tabular-nums">{formatPrice(turno.efectivoEsperado)}</span>
                </Link>
              </Button>
            )}
            <Button type="button" variant="outline" onClick={() => setGustosOpen(true)}>
              <IceCreamCone />
              Gustos
              {gustosPendientes.length > 0 && (
                <span className="ml-0.5 grid min-w-5 place-items-center rounded bg-primary px-1.5 text-xs font-semibold text-primary-foreground tabular-nums">
                  {gustosPendientes.length}
                </span>
              )}
            </Button>
            <Button type="button" variant="outline" onClick={() => setVentasOpen(true)} title="Últimas ventas">
              <History />
              <span className="@max-4xl:sr-only">Últimas ventas</span>
            </Button>
            <Button type="button" variant="outline" aria-pressed={autoImprimir} onClick={alternarAutoImprimir} title="Imprimir el ticket automáticamente al cobrar">
              <Printer />
              <span className="@max-4xl:sr-only">Auto-imprimir</span>
              <span className={cn("rounded px-1.5 text-xs font-semibold", autoImprimir ? "bg-pistacho text-chocolate" : "bg-secondary text-muted-foreground")}>
                {autoImprimir ? "Sí" : "No"}
              </span>
            </Button>
          </div>
        </div>

        {!buscando && todosLosGrupos.length > 1 && (
          <nav aria-label="Categorías" className="-mx-1 flex shrink-0 gap-1.5 overflow-x-auto px-1 py-0.5">
            {pestanias.map((p, i) => {
              const activa = categoria === p;
              const nombre = p === "todas" ? "Todo" : todosLosGrupos.find((g) => g.categoria.idCategoria === p)?.categoria.nombre;
              return (
                <button
                  key={String(p)}
                  type="button"
                  aria-pressed={activa}
                  onClick={() => setCategoria(p)}
                  className={cn(
                    "flex h-9 shrink-0 items-center gap-1.5 whitespace-nowrap rounded-md border px-3 pointer-coarse:h-11 text-sm font-medium transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring",
                    activa ? "border-primary bg-primary text-primary-foreground" : "border-border bg-card hover:bg-secondary",
                  )}
                >
                  {nombre}
                  {i < 8 && <kbd className={cn("rounded px-1 text-[0.65rem] max-lg:hidden", activa ? "bg-primary-foreground/15" : "bg-secondary")}>F{i + 1}</kbd>}
                </button>
              );
            })}
          </nav>
        )}

        <div className="min-h-0 flex-1 overscroll-contain md:overflow-y-auto md:pr-1">
          {cargando ? (
            <div className="grid grid-cols-[repeat(auto-fill,minmax(10rem,1fr))] gap-2">
              {Array.from({ length: 8 }).map((_, i) => <Skeleton key={i} className="h-28" />)}
            </div>
          ) : productosQuery.error ? (
            <EmptyState icon={AlertCircle} title="No se pudieron cargar los productos" description={productosQuery.error.message} />
          ) : grupos.length === 0 && adicionales.length === 0 ? (
            <EmptyState icon={Store} title={busqueda ? "Sin resultados" : "No hay productos disponibles"} description={busqueda ? "Probá con otro nombre." : "Revisá el stock y la disponibilidad de los productos."} />
          ) : (
            <ProductPad
              grupos={grupos}
              enTicket={enTicket}
              onAgregar={agregarRapido}
              onConfigurar={setProductoConfig}
              adicionales={adicionales}
              adicionalesActivos={puedeLlevarAdicionales(items)}
              onAgregarAdicional={agregarAdicional}
              conTitulos={buscando || categoria === "todas"}
            />
          )}
        </div>
      </section>

      <TicketPanel {...ticket} className="hidden md:flex" />

      {/* Phone: the total and "Cobrar" are always in reach; the lines open in a sheet. */}
      <div className="fixed inset-x-0 bottom-0 z-20 flex items-center gap-2 border-t border-border bg-card px-3 pt-2 pb-[max(0.5rem,env(safe-area-inset-bottom))] md:hidden">
        <button
          type="button"
          onClick={() => setTicketOpen(true)}
          disabled={items.length === 0}
          className="flex min-h-12 min-w-0 flex-1 flex-col items-start justify-center rounded-md px-2 text-left focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
        >
          <span className="text-xs text-muted-foreground">
            {items.length === 0 ? "Tocá un producto" : `Ver ticket · ${unidades} ${unidades === 1 ? "unidad" : "unidades"}`}
          </span>
          <span className="text-2xl font-semibold leading-tight tabular-nums" aria-live="polite">{formatPrice(total)}</span>
        </button>
        <Button type="button" size="lg" className="h-12 px-8 text-base" disabled={items.length === 0} onClick={cobrar}>
          Cobrar
        </Button>
      </div>
      <Sheet open={ticketOpen && items.length > 0} onOpenChange={setTicketOpen}>
        <SheetContent side="bottom" className="bg-card p-0 pt-10 md:hidden">
          <SheetTitle className="sr-only">Ticket de la venta</SheetTitle>
          <SheetDescription className="sr-only">Productos cargados en esta venta.</SheetDescription>
          <TicketPanel {...ticket} className="flex max-h-[75dvh] rounded-none border-0" />
        </SheetContent>
      </Sheet>

      <BochasDialog
        product={productoConfig}
        adicionales={adicionalesQuery.data ?? []}
        maxCantidad={productoConfig ? disponible(productoConfig.idProducto) : 0}
        onClose={() => setProductoConfig(null)}
        onConfirm={(product, cantidad, bochas, adicionales) => {
          agregar(product, cantidad, bochas, adicionales);
          setProductoConfig(null);
        }}
      />

      <GustosSheet open={gustosOpen} onOpenChange={setGustosOpen} pendientes={gustosPendientes} />
      <UltimasVentasSheet open={ventasOpen} onOpenChange={setVentasOpen} onReimprimir={imprimir} />

      <CobroDialog
        open={cobroOpen}
        total={total}
        procesando={venta.isPending}
        gustosViejos={gustosViejos}
        onClose={() => setCobroOpen(false)}
        onConfirm={confirmarCobro}
      />

      <Dialog open={!!mostrarExito} onOpenChange={(abierto) => !abierto && setMostrarExito(null)}>
        {mostrarExito && (
          <DialogContent
            className="max-w-md rounded-xl bg-card text-center"
            onKeyDown={(e) => {
              if (e.key === "Enter") {
                e.preventDefault();
                setMostrarExito(null);
              } else if (e.key === "i" || e.key === "I") {
                e.preventDefault();
                document.getElementById("imprimir-factura-venta")?.querySelector("button")?.click();
              }
            }}
          >
            <DialogHeader className="items-center text-center sm:text-center">
              <CheckCircle2 className="size-10 text-success" aria-hidden="true" />
              <DialogTitle>Venta registrada</DialogTitle>
              <DialogDescription>
                {formatPrice(mostrarExito.total)} · {metodoPagoLabel(mostrarExito.metodoPago)} · {etiquetaFacturacion(mostrarExito)}
              </DialogDescription>
            </DialogHeader>
            {mostrarExito.metodoPago === "efectivo" && mostrarExito.vuelto != null && mostrarExito.vuelto > 0 && (
              <div className="rounded-lg bg-secondary/60 px-4 py-4">
                <p className="text-sm font-semibold text-muted-foreground">Vuelto</p>
                <p className="text-6xl font-semibold tabular-nums">{formatPrice(mostrarExito.vuelto)}</p>
              </div>
            )}
            {mostrarExito.facturacion === "SOLICITADA" && (
              <div id="imprimir-factura-venta" className="rounded-lg border border-border px-4 py-3">
                <FacturaVentaEstado pedido={mostrarExito} onImprimir={(c) => factura.imprimir(c, mostrarExito)} />
              </div>
            )}
            <DialogFooter className="gap-2 sm:justify-center">
              <Button type="button" variant="outline" onClick={() => imprimir(mostrarExito)}>
                <Printer />
                Imprimir ticket
              </Button>
              <Button type="button" onClick={() => setMostrarExito(null)}>
                Nueva venta
                <kbd className="ml-1 rounded bg-primary-foreground/15 px-1.5 text-xs">Enter</kbd>
              </Button>
            </DialogFooter>
          </DialogContent>
        )}
      </Dialog>

      {pedidoImprimir && <TicketImprimible venta={pedidoImprimir.venta} />}
      {factura.nodo}
    </div>
  );
}
