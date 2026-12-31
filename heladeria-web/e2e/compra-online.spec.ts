import { expect, test, type APIRequestContext, type Browser, type Page } from "@playwright/test";
import { API_URL, USUARIOS, abrirCajaSiEstaCerrada, auth, cambiarEstado, monto, producto, stockEnvases, token } from "./support/entorno";

// CP-E2E-08, 09 and 18 (plan_pruebas.md): an online order from the cart to the counter, by transfer and in cash.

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

/** Leaves only one "Pote 1/2 Kg" of chocolate in the cart and goes to the checkout. */
async function llenarCarrito(page: Page, idProducto: number) {
  await page.goto("/cart");
  await expect(page.getByRole("heading").first()).toBeVisible();
  await page.evaluate(() => Object.keys(localStorage).filter((k) => /cart|last-order/.test(k)).forEach((k) => localStorage.removeItem(k)));
  await page.goto(`/products/${idProducto}`);
  await page.getByRole("button", { name: "Chocolate", exact: true }).click();
  await page.getByRole("button", { name: "Agregar al carrito" }).click();
  await expect(page.getByText("1 × Pote 1/2 Kg agregado al carrito")).toBeVisible();
  await page.goto("/checkout");
}

async function misPedidos(request: APIRequestContext) {
  return (await request.get(`${API_URL}/pedidos`, { headers: auth(await token(request, "cliente")) })).json();
}

const carritoVacio = (page: Page) => page.getByText("¡Tu carrito está con hambre!");

test("CP-E2E-08 · el cliente transfiere un pote para retirar y el local lo prepara y lo entrega", async ({ browser, request }) => {
  const pote = await producto(request, "Pote 1/2 Kg");
  const stockAntes = await stockEnvases(request, pote.idProducto);

  // 1. The customer builds the pote. Flavour limit: a third one cannot be chosen.
  const cliente = await pantalla(browser, "cliente");
  await cliente.goto(`/products/${pote.idProducto}`);
  await cliente.getByRole("button", { name: "Chocolate", exact: true }).click();
  await cliente.getByRole("button", { name: "Vainilla", exact: true }).click();
  await expect(cliente.getByText("2/2")).toBeVisible();
  await expect(cliente.getByRole("button", { name: "Frutilla", exact: true })).toBeDisabled();
  await cliente.getByRole("button", { name: "Agregar al carrito" }).click();
  await expect(cliente.getByText("1 × Pote 1/2 Kg agregado al carrito")).toBeVisible();
  await cliente.goto("/cart");
  await cliente.getByRole("link", { name: "Finalizar pedido" }).click();

  // 2. Pick-up is always paid by transfer: nothing else is offered.
  await expect(cliente.getByLabel("Retiro en local")).toBeChecked();
  await expect(cliente.getByLabel("Transferencia bancaria")).toBeChecked();
  await expect(cliente.getByLabel("Efectivo")).toHaveCount(0);
  await expect(cliente.getByText("Mercado Pago")).toHaveCount(0);
  await cliente.getByRole("button", { name: "Confirmar pedido" }).click();

  // 3. The pop-up: total and alias. "Ya transferí" ends the purchase; leaving at once does not bring the cart back.
  const popup = cliente.getByRole("dialog", { name: "Transferí para terminar tu compra" });
  await expect(popup.getByText("ALIAS.DE.PRUEBA")).toBeVisible();
  const [creado] = await misPedidos(request);
  const idPedido: number = creado.idPedido;
  await expect(popup.getByText(monto(creado.total))).toBeVisible();
  expect(await stockEnvases(request, pote.idProducto), "el pedido reserva el envase").toBe(stockAntes - 1);
  await popup.getByRole("button", { name: "Ya transferí" }).click();
  await expect(cliente.getByText("Le avisamos al local", { exact: true })).toBeVisible();
  await cliente.goto("/cart");
  await expect(carritoVacio(cliente)).toBeVisible();

  // 4. The shop confirms it and moves it along the queue (the cards show the tracking number).
  await cambiarEstado(request, idPedido, "PAGADO");
  const local = await pantalla(browser, "admin");
  await local.goto("/admin/pedidos");
  const seguimiento: string = creado.numeroSeguimiento;
  await tarjeta(local, "Para preparar", seguimiento).getByRole("button", { name: "Tomar y preparar" }).click();
  await tarjeta(local, "En preparación", seguimiento).getByRole("button", { name: "Listo para retirar" }).click();
  await tarjeta(local, "Listos / en camino", seguimiento).getByRole("button", { name: "Entregar" }).click();
  await expect(tarjeta(local, "Entregados hoy", seguimiento)).toBeVisible();

  // 5. The customer sees it delivered, and the history keeps every step.
  await cliente.goto("/orders");
  const pedido = cliente.getByRole("article").filter({ has: cliente.getByRole("heading", { name: `Pedido #${idPedido}` }) });
  await expect(pedido.getByText("Entregado").first()).toBeVisible();
  const detalle = (await misPedidos(request)).find((p: { idPedido: number }) => p.idPedido === idPedido);
  expect(detalle.historial.map((h: { estado: string }) => h.estado)).toEqual([
    "PENDIENTE", "PAGADO", "EN_PREPARACION", "LISTO_PARA_RETIRO", "ENTREGADO",
  ]);

  await cliente.context().close();
  await local.context().close();
});

test("CP-E2E-09 · cerrar el pop up no pierde ni duplica el pedido, y se puede avisar después", async ({ browser, request }) => {
  const pote = await producto(request, "Pote 1/2 Kg");
  const stockAntes = await stockEnvases(request, pote.idProducto);
  const cliente = await pantalla(browser, "cliente");
  await llenarCarrito(cliente, pote.idProducto);
  await cliente.setViewportSize({ width: 390, height: 844 });
  await cliente.getByRole("button", { name: "Confirmar pedido" }).click();
  const popup = cliente.getByRole("dialog", { name: "Transferí para terminar tu compra" });
  await expect(popup).toBeVisible();
  // On a phone everything fits, and a tap outside does not close it.
  await expect(popup.getByRole("button", { name: "Ya transferí" })).toBeInViewport();
  expect(await cliente.evaluate(() => document.documentElement.scrollWidth - window.innerWidth)).toBe(0);
  await cliente.mouse.click(5, 5);
  await expect(popup).toBeVisible();
  await popup.getByRole("button", { name: "Transferir más tarde" }).click();
  await cliente.waitForURL(/\/orders$/);

  // The cart is still there: confirming the same again shows the same order.
  const [creado] = await misPedidos(request);
  await cliente.goto("/checkout");
  await expect(cliente.getByRole("button", { name: `Terminar el pedido #${creado.idPedido}` })).toBeVisible();
  await cliente.getByRole("button", { name: "Confirmar pedido" }).click();
  await expect(popup.getByText(`Pedido #${creado.idPedido}.`)).toBeVisible();
  expect((await misPedidos(request))[0].idPedido, "no se creó otro pedido").toBe(creado.idPedido);
  expect(await stockEnvases(request, pote.idProducto)).toBe(stockAntes - 1);

  // From "Mis pedidos" it ends the same way.
  await popup.getByRole("button", { name: "Transferir más tarde" }).click();
  await cliente.waitForURL(/\/orders$/);
  const pedido = cliente.getByRole("article").filter({ has: cliente.getByRole("heading", { name: `Pedido #${creado.idPedido}` }) });
  await pedido.getByRole("button", { name: "Ya transferí" }).click();
  await expect(pedido.getByText("Ya le avisamos al local.")).toBeVisible();
  await cliente.goto("/cart");
  await expect(carritoVacio(cliente)).toBeVisible();
  await cambiarEstado(request, creado.idPedido, "CANCELADO", "Fin de la prueba");
  await cliente.context().close();
});

test("CP-E2E-18 · delivery en efectivo: se prepara sin pagar y entra a la caja al entregarlo", async ({ browser, request }) => {
  const t = await token(request, "admin");
  const efectivoEsperado = async () =>
    (await (await request.get(`${API_URL}/caja/turno-actual`, { headers: auth(t) })).json()).efectivoEsperado;
  const antes = await efectivoEsperado();
  const pote = await producto(request, "Pote 1/2 Kg");
  const cliente = await pantalla(browser, "cliente");
  await llenarCarrito(cliente, pote.idProducto);
  await cliente.getByLabel("Delivery").click();
  await cliente.getByLabel("Efectivo").click();
  await expect(cliente.getByText(/en efectivo cuando te lo llevemos/)).toBeVisible();
  // Going back to pick-up takes cash away.
  await cliente.getByLabel("Retiro en local").click();
  await expect(cliente.getByLabel("Transferencia bancaria")).toBeChecked();
  await cliente.getByLabel("Delivery").click();
  await cliente.getByLabel("Efectivo").click();
  await cliente.getByRole("button", { name: "Confirmar pedido" }).click();
  await cliente.waitForURL(/\/orders$/);
  const [creado] = await misPedidos(request);
  expect(creado.metodoPago).toBe("efectivo");
  await cliente.goto("/cart");
  await expect(carritoVacio(cliente)).toBeVisible();

  const local = await pantalla(browser, "admin");
  await local.goto("/admin/pedidos");
  const seguimiento: string = creado.numeroSeguimiento;
  await expect(tarjeta(local, "Para preparar", seguimiento).getByText("Efectivo, se cobra al entregar")).toBeVisible();
  await tarjeta(local, "Para preparar", seguimiento).getByRole("button", { name: "Tomar y preparar" }).click();
  await tarjeta(local, "En preparación", seguimiento).getByRole("button", { name: "Enviar" }).click();
  expect(await efectivoEsperado()).toBe(antes);
  await tarjeta(local, "Listos / en camino", seguimiento).getByRole("button", { name: "Entregar y cobrar" }).click();
  await expect(tarjeta(local, "Entregados hoy", seguimiento)).toBeVisible();
  expect(await efectivoEsperado()).toBe(antes + creado.total);
  await cliente.context().close();
  await local.context().close();
});

test("CP-E2E-21 · un pote y cuatro adicionales: cada uno con su cantidad", async ({ browser, request }, info) => {
  const pote = await producto(request, "Pote 1/2 Kg");
  const { precioBase } = await (await request.get(`${API_URL}/productos/${pote.idProducto}`)).json();
  const stockAntes = await stockEnvases(request, pote.idProducto);
  const cliente = await pantalla(browser, "cliente");
  await cliente.setViewportSize({ width: 360, height: 800 });
  await cliente.goto("/cart");
  await expect(cliente.getByRole("heading").first()).toBeVisible();
  await cliente.evaluate(() => Object.keys(localStorage).filter((k) => /cart|last-order/.test(k)).forEach((k) => localStorage.removeItem(k)));
  await cliente.goto(`/products/${pote.idProducto}`);
  await cliente.getByRole("button", { name: "Chocolate", exact: true }).click();
  const cremora = cliente.getByRole("group", { name: "Cantidad de Cremora" });
  for (let i = 0; i < 4; i++) await cremora.getByRole("button", { name: "Sumar unidad" }).click();
  await expect(cliente.getByText(monto(precioBase + 4 * 200))).toBeVisible();
  expect(await cliente.evaluate(() => document.documentElement.scrollWidth - window.innerWidth)).toBe(0);
  await info.attach("producto", { body: await cliente.screenshot({ fullPage: true }), contentType: "image/png" });
  await cliente.getByRole("button", { name: "Agregar al carrito" }).click();
  await expect(cremora).toContainText("0");

  // In the cart it is a line of its own: another pote does not multiply the add-ons.
  await cliente.goto("/cart");
  await cliente.getByRole("group", { name: "Cantidad de Pote 1/2 Kg" }).getByRole("button", { name: "Sumar unidad" }).click();
  await expect(cremora).toContainText("4");
  await expect(cliente.getByText(monto(2 * precioBase + 4 * 200)).first()).toBeVisible();
  await info.attach("carrito", { body: await cliente.screenshot({ fullPage: true }), contentType: "image/png" });

  // Without the pote they go too: add-ons are never sold alone.
  const guardado = await cliente.evaluate(() => JSON.stringify(Object.entries(localStorage).filter(([k]) => /-cart/.test(k))));
  await cliente.getByRole("button", { name: "Eliminar Pote 1/2 Kg" }).click();
  await expect(carritoVacio(cliente)).toBeVisible();
  await cliente.evaluate((g) => (JSON.parse(g) as [string, string][]).forEach(([k, v]) => localStorage.setItem(k, v)), guardado);
  // And a palito does not offer them.
  const palito = await producto(request, "Palito de Crema");
  await cliente.goto(`/products/${palito.idProducto}`);
  await expect(cliente.getByRole("button", { name: "Agregar al carrito" })).toBeVisible();
  await expect(cliente.getByText("Agregar adicionales")).toHaveCount(0);

  await cliente.goto("/checkout");
  await cliente.getByRole("button", { name: "Confirmar pedido" }).click();
  await expect(cliente.getByRole("dialog", { name: "Transferí para terminar tu compra" })).toBeVisible();
  const [creado] = await misPedidos(request);
  expect(creado.total).toBe(2 * precioBase + 4 * 200);
  expect(creado.detalles.map((d: { producto: string; cantidad: number }) => [d.producto, d.cantidad]))
    .toEqual(expect.arrayContaining([["Pote 1/2 Kg", 2], ["Cremora", 4]]));
  await cambiarEstado(request, creado.idPedido, "CANCELADO", "Fin de la prueba");
  expect(await stockEnvases(request, pote.idProducto)).toBe(stockAntes);
  await cliente.context().close();
});

test("CP-E2E-20 · el servidor no acepta retiro en efectivo ni Mercado Pago", async ({ request }) => {
  const pote = await producto(request, "Pote 1/2 Kg");
  const headers = auth(await token(request, "cliente"));
  for (const metodoPago of ["efectivo", "mercado_pago"]) {
    const res = await request.post(`${API_URL}/pedidos`, {
      headers,
      data: { metodoEntrega: "retiro", metodoPago, detalles: [{ idProducto: pote.idProducto, cantidad: 1, idsSabor: [1] }] },
    });
    expect(res.status(), metodoPago).toBe(400);
    expect((await res.json()).message).toMatch(/transferencia/);
  }
});
