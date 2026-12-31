import { expect, test } from "@playwright/test";
import { API_URL, USUARIOS, abrirCajaSiEstaCerrada, auth, cerrarCajaSiEstaAbierta, producto, token } from "./support/entorno";

// CP-E2E-15 (plan_pruebas.md): the online store opens and closes with the till, and can be paused during the shift.

test("CP-E2E-15 · la tienda online se cierra y se abre con la caja", async ({ browser, request }) => {
  const t = await token(request, "admin");
  const tCliente = await token(request, "cliente");
  await cerrarCajaSiEstaAbierta(request, t);
  await abrirCajaSiEstaCerrada(request, t);
  const pote = await producto(request, "Pote 1/2 Kg");
  const pedir = () => request.post(`${API_URL}/pedidos`, {
    headers: auth(tCliente),
    data: { metodoEntrega: "retiro", metodoPago: "transferencia", detalles: [{ idProducto: pote.idProducto, cantidad: 1, idsSabor: [1] }] },
  });

  const cliente = await (await browser.newContext({ storageState: USUARIOS.cliente.estado })).newPage();
  await cliente.goto(`/products/${pote.idProducto}`);
  await cliente.getByRole("button", { name: "Chocolate", exact: true }).click();
  await cliente.getByRole("button", { name: "Agregar al carrito" }).click();
  await expect(cliente.getByText("1 × Pote 1/2 Kg agregado al carrito")).toBeVisible();

  // 1. Closing the till closes the store.
  const local = await (await browser.newContext({ storageState: USUARIOS.admin.estado })).newPage();
  await local.goto("/admin/caja");
  await expect(local.getByRole("button", { name: "Web abierta" })).toBeVisible();
  await local.getByRole("button", { name: "Cerrar caja" }).click();
  const cierre = local.getByRole("dialog", { name: "Cerrar caja" });
  await expect(cierre.getByText(/También se cierra la tienda online/)).toBeVisible();
  await cierre.getByLabel("Efectivo contado").fill("1000");
  await cierre.getByRole("button", { name: "Cerrar caja" }).click();
  await expect(local.getByRole("button", { name: "Web cerrada" })).toBeVisible();

  // 2. The customer is told, keeps the cart and cannot order; the server rejects it too.
  await cliente.goto("/checkout");
  await expect(cliente.getByText("Ahora estamos cerrados.")).toBeVisible();
  await expect(cliente.getByRole("button", { name: "Estamos cerrados" })).toBeDisabled();
  await cliente.setViewportSize({ width: 390, height: 844 });
  expect(await cliente.evaluate(() => document.documentElement.scrollWidth - window.innerWidth)).toBe(0);
  await cliente.setViewportSize({ width: 1440, height: 900 });
  const directo = await pedir();
  expect(directo.status()).toBe(400);
  expect((await directo.json()).message).toContain("cerrada");

  // 3. It cannot be opened without the till: the button sends to open it.
  await local.goto("/admin/pedidos");
  await local.getByRole("button", { name: "Web cerrada" }).click();
  await expect(local.getByText("La tienda online se abre sola al abrir la caja.")).toBeVisible();
  await local.getByRole("link", { name: "Ir a la caja" }).click();
  await local.waitForURL(/\/admin\/caja$/);
  await local.getByLabel("Efectivo en caja").fill("1000");
  await local.getByRole("button", { name: /Abrir caja/ }).click();
  await expect(local.getByRole("button", { name: "Web abierta" })).toBeVisible();
  await cliente.reload();
  await expect(cliente.getByRole("button", { name: "Confirmar pedido" })).toBeEnabled();
  await expect(cliente.getByText("Ahora estamos cerrados.")).toBeHidden();

  // 4. A pause during the shift: the till stays open and "Volver" changes nothing.
  await local.getByRole("button", { name: "Web abierta" }).click();
  await local.getByRole("button", { name: "Volver" }).click();
  await local.getByRole("button", { name: "Web abierta" }).click();
  await local.getByRole("button", { name: "Cerrar tienda" }).click();
  await expect(local.getByRole("button", { name: "Web cerrada" })).toBeVisible();
  expect((await pedir()).status()).toBe(400);
  expect((await request.get(`${API_URL}/caja/turno-actual`, { headers: auth(t) })).status()).toBe(200);
  await local.getByRole("button", { name: "Web cerrada" }).click();
  await local.getByRole("button", { name: "Abrir tienda" }).click();
  await expect(local.getByRole("button", { name: "Web abierta" })).toBeVisible();

  await cerrarCajaSiEstaAbierta(request, t);
  await cliente.context().close();
  await local.context().close();
});
