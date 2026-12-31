import { expect, test } from "@playwright/test";
import { API_URL, USUARIOS, abrirCajaSiEstaCerrada, auth, cerrarCajaSiEstaAbierta, producto, token } from "./support/entorno";

// CP-E2E-14 (plan_pruebas.md): an online order paid by transfer, from the store to the cash shift.

test("CP-E2E-14 · el cliente paga por transferencia y el local la confirma y la suma a la caja", async ({ browser, request }) => {
  const t = await token(request, "admin");
  await abrirCajaSiEstaCerrada(request, t);
  const pote = await producto(request, "Pote 1/2 Kg");

  // 1. The customer chooses to transfer: no Mercado Pago, and the pop-up shows where to.
  const cliente = await (await browser.newContext({ storageState: USUARIOS.cliente.estado })).newPage();
  await cliente.goto(`/products/${pote.idProducto}`);
  await cliente.getByRole("button", { name: "Chocolate", exact: true }).click();
  await cliente.getByRole("button", { name: "Agregar al carrito" }).click();
  await expect(cliente.getByText("1 × Pote 1/2 Kg agregado al carrito")).toBeVisible();
  await cliente.goto("/checkout");
  await cliente.getByLabel("Transferencia bancaria").click();
  await expect(cliente.getByText(/Vas a transferir/)).toBeVisible();
  // The demo customer already has a phone (saved before WhatsApp alerts existed): it is not asked again.
  await expect(cliente.getByRole("heading", { name: "¿Te avisamos por WhatsApp?" })).toBeHidden();
  await cliente.getByRole("button", { name: "Confirmar pedido" }).click();

  await cliente.getByRole("dialog").getByRole("button", { name: "Transferir más tarde" }).click();
  await cliente.waitForURL(/\/orders$/);
  await expect(cliente.getByText("¡Registramos tu pedido!")).toBeVisible();
  const [creado] = await (await request.get(`${API_URL}/pedidos`, { headers: auth(await token(request, "cliente")) })).json();
  expect(creado.metodoPago).toBe("transferencia");
  const pedido = cliente.getByRole("article").filter({ has: cliente.getByRole("heading", { name: `Pedido #${creado.idPedido}` }) });
  const datos = pedido.getByRole("region", { name: "Datos para transferir" });
  await expect(datos.getByText("ALIAS.DE.PRUEBA")).toBeVisible();
  const whatsapp = await datos.getByRole("link", { name: "Enviar por WhatsApp" }).getAttribute("href");
  expect(decodeURIComponent(whatsapp!)).toContain(`pedido #${creado.idPedido}`);
  // Nothing sticks out of the screen on a phone.
  await cliente.setViewportSize({ width: 390, height: 844 });
  expect(await cliente.evaluate(() => document.documentElement.scrollWidth - window.innerWidth)).toBe(0);
  await cliente.setViewportSize({ width: 1440, height: 900 });

  // 2. "Ya transferí" alerts the shop; "not there yet" goes back to the customer, who insists.
  await cliente.goto("/orders");
  await datos.getByRole("button", { name: "Ya transferí" }).click();
  await expect(datos.getByText("Ya le avisamos al local.")).toBeVisible();
  await cliente.goto("/cart");
  await expect(cliente.getByText("¡Tu carrito está con hambre!")).toBeVisible();
  await cliente.goto("/orders");
  // The banner shows the oldest alert first: take whatever another test left waiting.
  const pendientes: { idPedido: number; pendiente: boolean }[] =
    await (await request.get(`${API_URL}/notificaciones/pendientes`, { headers: auth(t) })).json();
  for (const p of pendientes.filter((p) => p.pendiente)) {
    await request.post(`${API_URL}/admin/pedidos/${p.idPedido}/tomar`, { headers: auth(t) });
  }
  const local = await (await browser.newContext({ storageState: USUARIOS.admin.estado })).newPage();
  await local.goto("/admin/mostrador");
  const banda = local.getByRole("status").filter({ hasText: `Pedido #${creado.idPedido}` });
  await expect(banda.getByText("Revisar transferencia")).toBeVisible();
  await banda.getByRole("button", { name: "Revisar" }).click();
  const panel = local.getByRole("dialog");
  await panel.getByRole("button", { name: "Todavía no la veo" }).click();
  await expect(panel.getByText(/todavía no había llegado/)).toBeVisible();
  await expect(banda).toBeHidden();
  await expect(datos.getByText(/Todavía no vemos tu transferencia/)).toBeVisible();
  await datos.getByRole("button", { name: "Avisar de nuevo" }).click();
  await expect(banda).toBeVisible();

  // 3. With the till closed the transfer cannot be confirmed.
  await cerrarCajaSiEstaAbierta(request, t);
  await local.goto("/admin/pedidos");
  const tarjeta = (columna: string) =>
    local.getByRole("region", { name: columna }).getByRole("listitem").filter({ hasText: creado.numeroSeguimiento });
  await expect(tarjeta("Esperando pago").getByText("Avisó que transfirió")).toBeVisible();
  await tarjeta("Esperando pago").getByRole("button", { name: "Confirmar transferencia" }).click();
  await panel.getByRole("button", { name: "Confirmar transferencia" }).click();
  await panel.getByRole("button", { name: "Sí, llegó" }).click();
  await expect(local.getByText("Abrí la caja antes de confirmar la transferencia")).toBeVisible();

  // 4. With the till open it is paid and joins the shift, without touching the expected cash.
  const apertura = await request.post(`${API_URL}/caja/turnos`, { headers: auth(t), data: { fondoInicial: 5000 } });
  expect(apertura.ok()).toBeTruthy();
  await panel.getByRole("button", { name: "Sí, llegó" }).click();
  await expect(panel.getByRole("button", { name: "Tomar y preparar" })).toBeVisible();
  const turno = await (await request.get(`${API_URL}/caja/turno-actual`, { headers: auth(t) })).json();
  expect(turno.ventasTransferencia).toBe(creado.total);
  expect(turno.efectivoEsperado).toBe(5000);
  await local.goto("/admin/caja");
  await expect(local.getByRole("row").filter({ hasText: "Transferencia" }).filter({ hasText: "Web" })).toBeVisible();

  // 5. The customer sees it was received.
  await cliente.goto("/orders");
  await expect(pedido.getByText("Pago recibido. En un ratito lo confirmamos.")).toBeVisible();
  await expect(datos).toBeHidden();

  await cerrarCajaSiEstaAbierta(request, t);
  await cliente.context().close();
  await local.context().close();
});
