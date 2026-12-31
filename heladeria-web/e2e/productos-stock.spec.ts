import { expect, test } from "@playwright/test";
import { USUARIOS, abrirCajaSiEstaCerrada, cambiarEstado, pedirPorTransferencia, producto, stockEnvases, token } from "./support/entorno";

// CP-E2E-19 (plan_pruebas.md): editing a product with a screen older than the last sale.

test("CP-E2E-19 · editar un producto no pisa el stock que se vendió mientras tanto", async ({ browser, request }) => {
  await abrirCajaSiEstaCerrada(request, await token(request, "admin"));
  const pote = await producto(request, "Pote 1/2 Kg");
  const stock = await stockEnvases(request, pote.idProducto);
  const vender = async () => cambiarEstado(request, await pedirPorTransferencia(request, pote.idProducto), "PAGADO");
  const panel = await (await browser.newContext({ storageState: USUARIOS.admin.estado })).newPage();

  // 1. Price from a list loaded before the sale: the stock is not touched.
  await panel.goto("/admin/productos");
  const fila = panel.getByRole("row").filter({ hasText: pote.nombre });
  await expect(fila).toBeVisible();
  await vender();
  await fila.getByRole("button", { name: /^Editar/ }).first().click();
  const precio = fila.getByRole("textbox").or(fila.getByRole("spinbutton")).first();
  await precio.fill("9999");
  await precio.press("Enter");
  await expect(fila.getByRole("button", { name: /9\.999/ })).toBeVisible();
  expect(await stockEnvases(request, pote.idProducto)).toBe(stock - 1);

  // 2. Stock typed over an old number: nothing is saved, and the second try goes through.
  await panel.goto(`/admin/productos/${pote.idProducto}/edit`);
  const campo = panel.getByLabel(/stock/i).first();
  await expect(campo).toHaveValue(String(stock - 1));
  await vender();
  await campo.fill(String(stock + 50));
  // After the warning the form asks for the current stock; saving again is then a decision, not an accident.
  const actualizado = panel.waitForResponse((r) => r.url().endsWith("/admin/productos") && r.request().method() === "GET");
  await panel.getByRole("button", { name: /guardar|actualizar/i }).click();
  await expect(panel.getByText(`había ${stock - 1} y ahora hay ${stock - 2}`)).toBeVisible();
  expect(await stockEnvases(request, pote.idProducto)).toBe(stock - 2);
  await expect(campo).toHaveValue(String(stock + 50));
  await actualizado;
  await panel.getByRole("button", { name: /guardar|actualizar/i }).click();
  await panel.waitForURL(/\/admin\/productos$/);
  expect(await stockEnvases(request, pote.idProducto)).toBe(stock + 50);
  await panel.context().close();
});
