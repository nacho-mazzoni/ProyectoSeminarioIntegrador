"use client";

import { useRouter } from "next/navigation";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useEffect, useState } from "react";
import { Banknote, Check, Landmark, Loader2, MapPinPlus, MessageCircle, ShieldAlert } from "lucide-react";
import { toast } from "sonner";
import { api } from "@/services/api";
import { useCart } from "@/context/cart-context";
import { useAuth } from "@/context/auth-context";
import { PageContainer } from "@/components/shared/PageContainer";
import { OrderSummary } from "@/components/cart/OrderSummary";
import { TransferenciaDialog } from "@/components/orders/TransferenciaDialog";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { RadioGroup, RadioGroupItem } from "@/components/ui/radio-group";
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@/components/ui/select";
import { Skeleton } from "@/components/ui/skeleton";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
  DialogTrigger,
} from "@/components/ui/dialog";
import { Checkbox } from "@/components/ui/checkbox";
import { useDatosTransferencia } from "@/hooks/use-datos-transferencia";
import { useTiendaOnline } from "@/hooks/use-tienda-online";
import { cn, isStaff, staffHome } from "@/lib/utils";
import { formatPrice } from "@/lib/cart-utils";
import { esperaTransferencia } from "@/lib/pedidos-utils";
import type { PedidoResponse } from "@/lib/types";
import { guardarUltimoPedido, leerUltimoPedido, lineasCompradas } from "@/lib/ultimo-pedido";

export default function CheckoutPage() {
  const qc = useQueryClient();
  const navigate = useRouter();
  const { items, clear } = useCart();
  const { user, isAuthenticated, isReady, refreshUser } = useAuth();
  const esStaff = isStaff(user?.rol);
  const { cerrada } = useTiendaOnline();
  // WhatsApp to tell the customer about the order (only asked when they did not give one yet).
  const [whatsapp, setWhatsapp] = useState("");
  const [aceptaWhatsapp, setAceptaWhatsapp] = useState(false);
  const { data: avisosConfig } = useQuery({ queryKey: ["avisos-config"], queryFn: api.avisos.config, staleTime: 30 * 60_000 });
  // Checks the phone as typed: accounts older than the WhatsApp alerts have it without its E.164 form.
  const pideWhatsapp = !!user && !user.telefono;

  useEffect(() => {
    if (isReady) {
      if (!isAuthenticated) {
        navigate.push("/login");
      } else if (isStaff(user?.rol)) {
        navigate.push(staffHome(user?.rol));
      }
    }
  }, [isReady, isAuthenticated, user, navigate]);
  const [addressId, setAddressId] = useState<number>();
  const [metodoEntrega, setMetodoEntrega] = useState("retiro");
  const isDelivery = metodoEntrega === "delivery";
  // Pick-up is always paid by transfer; a delivery can also be paid in cash at the door (same rule as the server).
  const { data: datosTransferencia } = useDatosTransferencia(isReady && isAuthenticated && !esStaff);
  const [pagoElegido, setPagoElegido] = useState("transferencia");
  const sinTransferencia = datosTransferencia === null;
  const metodoPago = !isDelivery ? "transferencia" : sinTransferencia ? "efectivo" : pagoElegido;
  const porTransferencia = metodoPago === "transferencia";
  const [porTransferir, setPorTransferir] = useState<PedidoResponse | null>(null);
  const [terminado, setTerminado] = useState(false);
  const [placing, setPlacing] = useState(false);
  const [addrOpen, setAddrOpen] = useState(false);
  const [addrCalle, setAddrCalle] = useState("");
  const [addrNumero, setAddrNumero] = useState("");
  const [addrCiudad, setAddrCiudad] = useState("");
  const [addrReferencia, setAddrReferencia] = useState("");
  const [addrIdZona, setAddrIdZona] = useState<string>("");
  const [codigoPromocion, setCodigoPromocion] = useState("");
  const [promocion, setPromocion] = useState<{ codigo: string; porcDesc: number } | null>(null);
  const [promoError, setPromoError] = useState("");

  const { data: addresses = [], isLoading } = useQuery({
    queryKey: ["addresses"],
    queryFn: api.direcciones.listar,
    enabled: isReady && isAuthenticated && !esStaff,
  });

  // The pop-up was closed without "Ya transferí": what was ordered is still in the cart.
  const { data: pedidos } = useQuery({ queryKey: ["orders"], queryFn: api.pedidos.listar, enabled: isReady && isAuthenticated && !esStaff });
  const ultimo = pedidos ? leerUltimoPedido() : null;
  const enElCarrito = ultimo?.carrito ? pedidos?.find((p) => p.idPedido === ultimo.order.idPedido && esperaTransferencia(p)) : undefined;
  const { data: zonas = [] } = useQuery({
    queryKey: ["zonas"],
    queryFn: api.zonas.listar,
    enabled: isReady && isAuthenticated && !esStaff,
  });

  const createAddress = useMutation({
    mutationFn: (payload: Parameters<typeof api.direcciones.crear>[0]) => api.direcciones.crear(payload),
    onSuccess: (newAddr) => {
      qc.invalidateQueries({ queryKey: ["addresses"] });
      setAddressId(newAddr.idDireccion);
      toast.success("Dirección agregada");
      setAddrCalle(""); setAddrNumero(""); setAddrCiudad(""); setAddrReferencia(""); setAddrIdZona("");
      setAddrOpen(false);
    },
    onError: (err) => {
      const msg = err instanceof Error ? err.message : "No se pudo guardar la dirección";
      console.error("Error al guardar dirección en checkout:", msg);
      toast.error(msg);
    },
  });

  const selectedAddress = addresses.find((a) => a.idDireccion === addressId) ?? addresses[0];
  const selectedAddressId = selectedAddress?.idDireccion;
  const selectedZone = zonas.find((z) => z.idZona === (selectedAddress?.idZona ?? 0));
  const subtotal = items.reduce((sum, item) => sum + item.unitPrice * item.quantity, 0);
  const discount = promocion ? (subtotal * promocion.porcDesc) / 100 : 0;

  const applyPromotion = async () => {
    const code = codigoPromocion.trim().toUpperCase();
    if (!code) { setPromoError("Ingresá un código promocional"); return; }
    try {
      const found = await api.promociones.validar(code);
      setPromocion({ codigo: found.codigo, porcDesc: Number(found.porcDesc) });
      setCodigoPromocion(found.codigo);
      setPromoError("");
      toast.success(`Promoción aplicada: ${found.porcDesc}% de descuento`);
    } catch (error) {
      setPromocion(null);
      setPromoError(error instanceof Error ? error.message : "El código no es válido o está vencido");
    }
  };

  if (esStaff) {
    return (
      <PageContainer className="py-16">
        <div className="mx-auto max-w-md space-y-4 text-center">
          <ShieldAlert className="mx-auto size-12 text-muted-foreground" />
          <h1 className="text-2xl font-semibold">Acceso denegado</h1>
          <p className="text-muted-foreground">Los usuarios del panel no pueden finalizar pedidos.</p>
          <Button className="rounded-full" onClick={() => navigate.push("/cart")}>Volver al carrito</Button>
        </div>
      </PageContainer>
    );
  }

  let shippingCost: number | null = 0;
  let shippingLabel: string | undefined = undefined;

  if (isDelivery) {
    if (selectedZone) {
      shippingCost = selectedZone.costoEnvio;
    } else {
      shippingCost = null;
      shippingLabel = addresses.length === 0 ? "Agregar dirección" : "Fuera de cobertura";
    }
  } else {
    shippingCost = 0;
    shippingLabel = "Gratis (retiro en local)";
  }

  const total = Math.max(0, subtotal - discount + (shippingCost ?? 0));

  const irAMisPedidos = () => {
    setTerminado(true);
    navigate.push("/orders");
  };

  if (terminado) {
    return (
      <PageContainer className="py-20 text-center">
        <Loader2 className="mx-auto size-8 animate-spin text-muted-foreground" />
        <p className="mt-4 text-muted-foreground" role="status">Te llevamos a tu pedido…</p>
      </PageContainer>
    );
  }

  if (items.length === 0 && !porTransferir) {
    return (
      <PageContainer className="py-20 text-center">
        <h1 className="text-2xl font-semibold">Tu carrito está vacío</h1>
        <Button className="mt-6" onClick={() => navigate.push("/catalog")}>
          Explorar el menú
        </Button>
      </PageContainer>
    );
  }

  const placeOrder = async () => {
    setPlacing(true);
    try {
      if (pideWhatsapp && whatsapp.trim() !== "") {
        // Saved first: an unreadable number stops here with a clear message, before the order exists.
        await api.clientes.actualizar({
          email: user!.email,
          telefono: whatsapp.trim(),
          ...(avisosConfig?.whatsappAutomatico ? { aceptaWhatsapp } : {}),
        });
        refreshUser().catch(() => { /* the order matters more */ });
      }
      const pedido = {
        metodoEntrega,
        ...(isDelivery && selectedAddressId ? { idDireccion: selectedAddressId } : {}),
        metodoPago,
        ...(promocion ? { codigoPromocion: promocion.codigo } : {}),
        detalles: items.map((i) => ({
          idProducto: i.product.idProducto,
          cantidad: i.quantity,
          idsSabor: i.sabores.length > 0 ? i.sabores.map((s) => s.idSabor) : undefined,
          idsAdicional: i.adicionales.length > 0 ? i.adicionales.map((a) => a.idAdicional) : undefined,
        })),
      };
      if (porTransferencia) {
        // The cart waits for "Ya transferí": coming back to confirm the same must not place the order twice.
        const solicitud = JSON.stringify(pedido);
        const previo = leerUltimoPedido();
        if (previo?.carrito && previo.solicitud === solicitud) {
          // From the list: the saved order may belong to another account of this browser.
          const actual = (await api.pedidos.listar()).find((p) => p.idPedido === previo.order.idPedido);
          if (actual && esperaTransferencia(actual)) {
            toast.info(`Ya habías registrado el pedido #${actual.idPedido}`);
            setPorTransferir(actual);
            return;
          }
        }
        const res = await api.pedidos.crear(pedido);
        guardarUltimoPedido({ order: res, paymentPending: false, carrito: lineasCompradas(items), solicitud });
        qc.invalidateQueries({ queryKey: ["orders"] });
        setPorTransferir(res);
      } else {
        const res = await api.pedidos.crear(pedido);
        guardarUltimoPedido({ order: res, paymentPending: false });
        qc.invalidateQueries({ queryKey: ["orders"] });
        toast.success(`Pedido #${res.idPedido} registrado`);
        clear();
        irAMisPedidos();
      }
    } catch (err) {
      const msg = err instanceof Error ? err.message : "Algo salió mal. Intentalo de nuevo.";
      console.error("Error al crear pedido:", msg);
      toast.error(msg);
      // It may have closed while they were filling this in.
      qc.invalidateQueries({ queryKey: ["tienda-online"] });
    } finally {
      setPlacing(false);
    }
  };

  return (
    <PageContainer className="py-10 md:py-14">
      <div className="animate-fade-up space-y-3">
        <p className="eyebrow eyebrow-rule">Checkout</p>
        <h1 className="text-headline">Finalizar pedido</h1>
      </div>

      {enElCarrito && datosTransferencia && !porTransferir && (
        <div className="mt-6 flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-caramelo bg-dorado/30 p-4 text-sm" role="status">
          <p>
            Ya registraste el pedido <strong>#{enElCarrito.idPedido}</strong> con productos de este carrito. Si cambiás algo y confirmás,
            se suma <strong>otro pedido</strong>.
          </p>
          <Button variant="outline" className="rounded-full" onClick={() => setPorTransferir(enElCarrito)}>
            Terminar el pedido #{enElCarrito.idPedido}
          </Button>
        </div>
      )}
      <div className="mt-8 grid gap-8 lg:grid-cols-[1.6fr_1fr]">
        <div className="space-y-8">
          <section className="rounded-3xl border border-border bg-card p-6 shadow-soft">
            <header className="mb-5 flex items-center gap-3">
              <span className="grid size-8 shrink-0 place-items-center rounded-full bg-primary font-display text-sm font-semibold text-primary-foreground">1</span>
              <div>
                <h2 className="text-title">Método de entrega</h2>
                <p className="text-sm text-muted-foreground">¿Lo retirás o te lo llevamos?</p>
              </div>
            </header>
            <RadioGroup value={metodoEntrega} onValueChange={setMetodoEntrega} className="gap-3">
              {[
                { id: "retiro", label: "Retiro en local" },
                { id: "delivery", label: "Delivery" },
              ].map((m) => (
                <Label
                  key={m.id}
                  htmlFor={`entrega-${m.id}`}
                  className={cn(
                    "flex cursor-pointer items-center gap-3 rounded-2xl border p-4 transition-colors",
                    metodoEntrega === m.id ? "border-primary bg-secondary ring-1 ring-primary" : "border-border hover:bg-secondary/60",
                  )}
                >
                  <RadioGroupItem id={`entrega-${m.id}`} value={m.id} />
                  <span className="font-medium">{m.label}</span>
                </Label>
              ))}
            </RadioGroup>

            {isDelivery ? (
              <div className="mt-4 space-y-3">
                <p className="text-sm font-medium">Dirección de entrega</p>
                {selectedAddress && !selectedZone && (
                  <p className="text-sm text-destructive">Esta dirección está fuera del área de cobertura de delivery.</p>
                )}
                {isLoading ? (
                  <div className="space-y-3">
                    <Skeleton className="h-20 w-full rounded-2xl" />
                    <Skeleton className="h-20 w-full rounded-2xl" />
                  </div>
                ) : addresses.length === 0 ? (
                  <p className="text-sm text-muted-foreground">No tenés direcciones guardadas.</p>
                ) : (
                  <RadioGroup value={String(selectedAddressId ?? "")} onValueChange={(v) => setAddressId(Number(v))} className="gap-3">
                    {addresses.map((a) => {
                      const z = zonas.find((z) => z.idZona === a.idZona);
                      return (
                        <Label
                          key={a.idDireccion}
                          htmlFor={`addr-${a.idDireccion}`}
                          className={cn(
                            "flex cursor-pointer items-start gap-3 rounded-2xl border p-4 transition-colors",
                            selectedAddressId === a.idDireccion ? "border-primary bg-secondary ring-1 ring-primary" : "border-border hover:bg-secondary/60",
                          )}
                        >
                          <RadioGroupItem id={`addr-${a.idDireccion}`} value={String(a.idDireccion)} className="mt-1" />
                          <span className="space-y-0.5 flex-1">
                            <span className="block font-semibold">{a.calle} {a.numero}</span>
                            <span className="block text-sm text-muted-foreground">{a.ciudad}</span>
                            {z && (
                              <span className="mt-1 inline-block rounded-full bg-primary/10 px-2.5 py-0.5 text-xs font-medium text-primary">
                                {z.nombreZona} — ${z.costoEnvio.toFixed(2)} envío
                              </span>
                            )}
                          </span>
                        </Label>
                      );
                    })}
                  </RadioGroup>
                )}
                <Dialog open={addrOpen} onOpenChange={setAddrOpen}>
                  <DialogTrigger asChild>
                    <Button variant="outline" size="sm" className="rounded-full">
                      <MapPinPlus className="size-4" />
                      Agregar dirección
                    </Button>
                  </DialogTrigger>
                  <DialogContent>
                    <DialogHeader>
                      <DialogTitle>Nueva dirección</DialogTitle>
                      <DialogDescription>Agregá un lugar de entrega para este pedido.</DialogDescription>
                    </DialogHeader>
                    <form
                      onSubmit={(e) => {
                        e.preventDefault();
                        if (!addrIdZona) { toast.error("Seleccioná una zona de envío"); return; }
                        createAddress.mutate({
                          calle: addrCalle,
                          numero: addrNumero,
                          ciudad: addrCiudad,
                          referencia: addrReferencia || undefined,
                          idZona: Number(addrIdZona),
                        });
                      }}
                      className="space-y-4"
                    >
                      <div className="grid grid-cols-[1fr_auto] gap-3">
                        <div className="space-y-2">
                          <Label htmlFor="addr-calle">Calle</Label>
                          <Input id="addr-calle" required value={addrCalle} onChange={(e) => setAddrCalle(e.target.value)} placeholder="Av. Siempre Viva" />
                        </div>
                        <div className="w-24 space-y-2">
                          <Label htmlFor="addr-numero">Número</Label>
                          <Input id="addr-numero" required value={addrNumero} onChange={(e) => setAddrNumero(e.target.value)} placeholder="123" />
                        </div>
                      </div>
                      <div className="space-y-2">
                        <Label htmlFor="addr-ciudad">Ciudad</Label>
                        <Input id="addr-ciudad" required value={addrCiudad} onChange={(e) => setAddrCiudad(e.target.value)} placeholder="Buenos Aires" />
                      </div>
                      <div className="space-y-2">
                        <Label htmlFor="addr-referencia">Referencia (opcional)</Label>
                        <Input id="addr-referencia" value={addrReferencia} onChange={(e) => setAddrReferencia(e.target.value)} placeholder="Casa blanca, timbre 3" />
                      </div>
                      <div className="space-y-2">
                        <Label htmlFor="addr-zona">Zona de envío</Label>
                        <Select value={addrIdZona} onValueChange={setAddrIdZona}>
                          <SelectTrigger id="addr-zona" className="h-11">
                            <SelectValue placeholder="Seleccionar zona" />
                          </SelectTrigger>
                          <SelectContent>
                            {zonas.map((z) => (
                              <SelectItem key={z.idZona} value={String(z.idZona)}>
                                {z.nombreZona} (${z.costoEnvio.toFixed(2)})
                              </SelectItem>
                            ))}
                          </SelectContent>
                        </Select>
                      </div>
                      <DialogFooter>
                        <Button type="submit" className="rounded-full" disabled={createAddress.isPending}>
                          {createAddress.isPending && <Loader2 className="size-4 animate-spin" />}
                          Guardar dirección
                        </Button>
                      </DialogFooter>
                    </form>
                  </DialogContent>
                </Dialog>
              </div>
            ) : (
              <div className="mt-4 rounded-2xl border border-dashed border-border bg-secondary/30 p-4 text-center text-sm text-muted-foreground">
                Retirá tu pedido por nuestra sucursal. No necesitás registrar una dirección.
              </div>
            )}
          </section>


          <section className="rounded-3xl border border-border bg-card p-6 shadow-soft">
            <header className="mb-5 flex items-center gap-3">
              <span className="grid size-8 shrink-0 place-items-center rounded-full bg-primary font-display text-sm font-semibold text-primary-foreground">2</span>
              <div>
                <h2 className="text-title">Método de pago</h2>
                <p className="text-sm text-muted-foreground">{isDelivery ? "Elegí cómo pagarlo." : "Se paga antes de retirarlo."}</p>
              </div>
            </header>
            <RadioGroup value={metodoPago} onValueChange={setPagoElegido} aria-label="Método de pago" className="gap-3">
              {[
                ...(sinTransferencia
                  ? []
                  : [{ id: "transferencia", label: "Transferencia bancaria", Icono: Landmark, detalle: "Al confirmar te mostramos el alias y el total para transferir." }]),
                ...(isDelivery
                  ? [{ id: "efectivo", label: "Efectivo", Icono: Banknote, detalle: "Le pagás a quien te lo lleva, cuando llega." }]
                  : []),
              ].map(({ id, label, Icono, detalle }) => (
                <Label
                  key={id}
                  htmlFor={`pago-${id}`}
                  className={cn(
                    "flex cursor-pointer items-start gap-3 rounded-2xl border p-4 transition-colors",
                    metodoPago === id ? "border-primary bg-secondary ring-1 ring-primary" : "border-border hover:bg-secondary/60",
                  )}
                >
                  <RadioGroupItem id={`pago-${id}`} value={id} className="mt-0.5" />
                  <Icono className="mt-0.5 size-5 shrink-0 text-muted-foreground" aria-hidden="true" />
                  <span className="space-y-1">
                    <span className="block font-medium">{label}</span>
                    <span className="block text-sm font-normal leading-snug text-muted-foreground">{detalle}</span>
                  </span>
                </Label>
              ))}
            </RadioGroup>
            {!isDelivery && sinTransferencia ? (
              <p className="text-sm text-destructive" role="alert">
                Los pedidos para retirar se pagan por transferencia, y en este momento no está disponible. Podés pedir con delivery.
              </p>
            ) : (
              <p className="mt-4 rounded-2xl bg-secondary/60 p-4 text-sm" role="status">
                {porTransferencia ? (
                  <>
                    Vas a transferir <strong>{formatPrice(total)}</strong>. {!isDelivery && "Los pedidos para retirar se pagan por transferencia. "}
                    Una vez que recibamos el pago, empezamos a preparar tu pedido.
                  </>
                ) : (
                  <>Vas a pagar <strong>{formatPrice(total)}</strong> en efectivo cuando te lo llevemos.</>
                )}
              </p>
            )}
          </section>

          <section className="rounded-3xl border border-border bg-card p-6 shadow-soft">
            <header className="mb-5 flex items-center gap-3">
              <span className="grid size-8 shrink-0 place-items-center rounded-full bg-primary font-display text-sm font-semibold text-primary-foreground">3</span>
              <div>
                <h2 className="text-title">Promoción</h2>
                <p className="text-sm text-muted-foreground">Aplicá un código porcentual vigente (opcional).</p>
              </div>
            </header>
            <div className="flex gap-2">
              <Input value={codigoPromocion} onChange={(e) => setCodigoPromocion(e.target.value.toUpperCase())} placeholder="CÓDIGO" disabled={!!promocion} aria-invalid={!!promoError} />
              <Button type="button" variant={promocion ? "outline" : "default"} onClick={() => promocion ? (setPromocion(null), setPromoError("")) : applyPromotion()}>
                {promocion ? <><Check className="size-4" /> Quitar</> : "Aplicar"}
              </Button>
            </div>
            {promocion && <p className="mt-2 text-sm text-success">Descuento aplicado: {formatPrice(discount)}</p>}
            {promoError && <p className="mt-2 text-sm text-destructive">{promoError}</p>}
          </section>

          {pideWhatsapp && (
            <section className="rounded-3xl border border-border bg-card p-6 shadow-soft">
              <header className="mb-5 flex items-center gap-3">
                <span className="grid size-8 shrink-0 place-items-center rounded-full bg-secondary text-primary">
                  <MessageCircle className="size-4" />
                </span>
                <div>
                  <h2 className="text-title">¿Te avisamos por WhatsApp?</h2>
                  <p className="text-sm text-muted-foreground">Opcional. Te escribimos si hay novedades de tu pedido.</p>
                </div>
              </header>
              <Label htmlFor="checkout-whatsapp" className="sr-only">Tu WhatsApp</Label>
              <Input
                id="checkout-whatsapp"
                type="tel"
                autoComplete="tel"
                value={whatsapp}
                onChange={(e) => setWhatsapp(e.target.value)}
                placeholder="Tu WhatsApp, con código de área (ej: 351 234-5678)"
              />
              {avisosConfig?.whatsappAutomatico && (
                <div className="mt-3 flex items-start gap-3">
                  <Checkbox
                    id="checkout-acepta-whatsapp"
                    checked={aceptaWhatsapp && whatsapp.trim() !== ""}
                    disabled={whatsapp.trim() === ""}
                    onCheckedChange={(v) => setAceptaWhatsapp(v === true)}
                    className="mt-0.5"
                  />
                  <Label htmlFor="checkout-acepta-whatsapp" className="cursor-pointer font-normal leading-snug">
                    Avisame automáticamente cuando acepten mi pedido y cuando esté listo
                  </Label>
                </div>
              )}
            </section>
          )}
        </div>

        <div className="lg:sticky lg:top-24 lg:h-fit">
          <OrderSummary shippingCost={shippingCost} shippingLabel={shippingLabel} discount={discount}>
            <Button
              size="lg"
              className="w-full rounded-full"
              onClick={placeOrder}
              disabled={placing || cerrada || (porTransferencia && !datosTransferencia) || (isDelivery && (!selectedAddressId || !selectedZone))}
            >
              {placing && <Loader2 className="size-4 animate-spin" />}
              {placing ? "Realizando pedido..." : cerrada ? "Estamos cerrados" : "Confirmar pedido"}
            </Button>
            {cerrada && (
              <p className="text-center text-sm text-muted-foreground">Tu carrito queda guardado para cuando abramos.</p>
            )}
          </OrderSummary>
        </div>
      </div>
      {porTransferir && datosTransferencia && (
        <TransferenciaDialog order={porTransferir} datos={datosTransferencia} onCerrar={irAMisPedidos} />
      )}
    </PageContainer>
  );
}
