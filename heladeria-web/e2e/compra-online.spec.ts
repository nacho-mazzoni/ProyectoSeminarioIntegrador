import { expect, test, type Browser, type Page } from "@playwright/test";
import { API_URL, USUARIOS, abrirCajaSiEstaCerrada, auth, notificarPagoMP, pedirConMercadoPago, producto, stockEnvases, token } from "./support/entorno";

// CP-E2E-08..09 (plan_pruebas.md): an online order from the cart to the counter, with Mercado Pago simulated.

test.beforeAll(async ({ request }) => {
  await abrirCajaSiEstaCerrada(request, await token(request, "admin"));
});

async function pantalla(browser: Browser, rol: keyof typeof USUARIOS): Promise<Page> {
  const contexto = await browser.newContext({ storageState: USUARIOS[rol].estado });
  return contexto.newPage();
}

/** The order's card in one column of the queue (/admin/pedidos), found by its tracking number. */
function tarjeta(page: Page, columna: string, seguimiento: string) {
  return page.getByRole("region", { name: columna }).getByRole("listitem").filter({ hasText: seguimiento });
}

test("CP-E2E-08 · el cliente paga un pote con Mercado Pago y el local lo prepara y lo entrega", async ({ browser, request }) => {
  const pote = await producto(request, "Pote 1/2 Kg");
  const stockAntes = await stockEnvases(request, pote.idProducto);

  // 1. The customer builds the pote and pays.
  const cliente = await pantalla(browser, "cliente");
  await cliente.goto(`/products/${pote.idProducto}`);
  await cliente.getByRole("button", { name: "Chocolate", exact: true }).click();
  await cliente.getByRole("button", { name: "Vainilla", exact: true }).click();
  await expect(cliente.getByText("2/2")).toBeVisible();
  // Flavour limit: a third one cannot be chosen.
  await expect(cliente.getByRole("button", { name: "Frutilla", exact: true })).toBeDisabled();
  await cliente.getByRole("button", { name: "Agregar al carrito" }).click();
  await expect(cliente.getByText("1 × Pote 1/2 Kg agregado al carrito")).toBeVisible();

  await cliente.goto("/cart");
  await cliente.getByRole("link", { name: "Finalizar pedido" }).click();
  await expect(cliente.getByRole("heading", { name: "Finalizar pedido" })).toBeVisible();
  await expect(cliente.getByLabel("Retiro en local")).toBeChecked();
  await cliente.getByRole("button", { name: "Confirmar y pagar" }).click();

  // 2. "Mercado Pago" (simulated) sends the customer back to the store with the order number.
  await cliente.waitForURL(/\/orders\?pago-simulado=\d+/);
  const idPedido = Number(new URL(cliente.url()).searchParams.get("pago-simulado"));
  expect(idPedido).toBeGreaterThan(0);
  expect(await stockEnvases(request, pote.idProducto), "el pedido reserva el envase").toBe(stockAntes - 1);

  // 3. Mercado Pago confirms the payment through the webhook.
  await notificarPagoMP(request, idPedido);

  // An approved payment empties the cart by itself.
  await cliente.goto("/cart");
  await expect(cliente.getByText("¡Tu carrito está con hambre!")).toBeVisible();

  // 4. The shop takes it and moves it along the queue (the cards show the tracking number).
  const t = await token(request, "admin");
  const pagado = await (await request.get(`${API_URL}/admin/pedidos/${idPedido}`, { headers: auth(t) })).json();
  expect(pagado.historial.at(-1).estado).toBe("PAGADO");
  const seguimiento: string = pagado.numeroSeguimiento ?? `#${idPedido}`;
  const local = await pantalla(browser, "admin");
  await local.goto("/admin/pedidos");
  await tarjeta(local, "Pagados", seguimiento).getByRole("button", { name: "Tomar y preparar" }).click();
  await tarjeta(local, "En preparación", seguimiento).getByRole("button", { name: "Listo para retirar" }).click();
  await tarjeta(local, "Listos / en camino", seguimiento).getByRole("button", { name: "Entregar" }).click();
  await expect(tarjeta(local, "Entregados hoy", seguimiento)).toBeVisible();

  // 5. The customer sees it delivered.
  await cliente.goto("/orders");
  const pedido = cliente.getByRole("article").filter({ has: cliente.getByRole("heading", { name: `Pedido #${idPedido}` }) });
  await expect(pedido.getByText("Entregado").first()).toBeVisible();

  // The history keeps every step (it is what the reports and the notices are built from).
  const detalle = await (await request.get(`${API_URL}/admin/pedidos/${idPedido}`, { headers: auth(t) })).json();
  expect(detalle.historial.map((h: { estado: string }) => h.estado)).toEqual([
    "PENDIENTE", "PAGADO", "EN_PREPARACION", "LISTO_PARA_RETIRO", "ENTREGADO",
  ]);

  await cliente.context().close();
  await local.context().close();
});

test("CP-E2E-09 · un pago rechazado deja el pedido esperando y se puede reintentar", async ({ browser, request }) => {
  const pote = await producto(request, "Pote 1/2 Kg");
  const stockAntes = await stockEnvases(request, pote.idProducto);
  const idPedido = await pedirConMercadoPago(request, pote.idProducto);
  expect(await stockEnvases(request, pote.idProducto)).toBe(stockAntes - 1);

  await notificarPagoMP(request, idPedido, false);
  expect(await stockEnvases(request, pote.idProducto), "el rechazo no suelta el envase").toBe(stockAntes - 1);

  const cliente = await pantalla(browser, "cliente");
  await cliente.goto("/orders");
  const pedido = cliente.getByRole("article").filter({ has: cliente.getByRole("heading", { name: `Pedido #${idPedido}` }) });
  await expect(pedido.getByRole("link", { name: "Reintentar el pago" })).toBeVisible();

  // The second attempt goes through: same order, nothing discounted twice.
  await notificarPagoMP(request, idPedido, true);
  await cliente.reload();
  await expect(pedido.getByText("Pagado").first()).toBeVisible();
  expect(await stockEnvases(request, pote.idProducto)).toBe(stockAntes - 1);
  await cliente.context().close();
});

test("CP-E2E-18 · con el pago rechazado, el cliente transfiere y el cajero lo confirma", async ({ browser, request }) => {
  const pote = await producto(request, "Pote 1/2 Kg");
  const idPedido = await pedirConMercadoPago(request, pote.idProducto);
  await notificarPagoMP(request, idPedido, false);
  const t = await token(request, "admin");
  const leer = async () => (await request.get(`${API_URL}/admin/pedidos/${idPedido}`, { headers: auth(t) })).json();
  const seguimiento: string = (await leer()).numeroSeguimiento;

  const cliente = await pantalla(browser, "cliente");
  await cliente.setViewportSize({ width: 390, height: 844 });
  await cliente.goto("/orders");
  const pedido = cliente.getByRole("article").filter({ has: cliente.getByRole("heading", { name: `Pedido #${idPedido}` }) });
  await expect(pedido.getByRole("region", { name: "Datos para transferir" }).getByText("ALIAS.DE.PRUEBA")).toBeVisible();
  expect(await cliente.evaluate(() => document.documentElement.scrollWidth - window.innerWidth)).toBe(0);

  const local = await pantalla(browser, "admin");
  await local.goto("/admin/pedidos");
  await expect(tarjeta(local, "Esperando pago", seguimiento).getByText("Pago rechazado")).toBeVisible();
  await tarjeta(local, "Esperando pago", seguimiento).getByText(seguimiento).click();
  const panel = local.getByRole("dialog");
  await expect(panel.getByRole("button", { name: "Pagó por transferencia" })).toBeVisible();
  await panel.getByRole("button", { name: "Pagó por transferencia" }).click();
  await panel.getByRole("button", { name: "Sí, llegó" }).click();
  await expect(panel.getByRole("button", { name: "Tomar y preparar" })).toBeVisible();

  const pagado = await leer();
  expect(pagado.historial.at(-1).estado).toBe("PAGADO");
  expect(pagado.metodoPago).toBe("transferencia");
  await local.goto("/admin");
  await expect(local.getByText(/Caja abierta desde el/)).toBeVisible();
  await cliente.context().close();
  await local.context().close();
});
