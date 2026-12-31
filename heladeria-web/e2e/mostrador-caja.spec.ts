import { expect, test } from "@playwright/test";
import { USUARIOS, cerrarCajaSiEstaAbierta, monto, producto, stockEnvases, token } from "./support/entorno";

// CP-E2E-10..12 (plan_pruebas.md): a day at the counter, from opening the till to closing it.
test.use({ storageState: USUARIOS.admin.estado });
test.describe.configure({ mode: "serial" });

const FONDO = 10_000;
const PALITO = 800; // Palito de Crema (datos de demo)
const RETIRO = 500;

test.beforeAll(async ({ request }) => {
  await cerrarCajaSiEstaAbierta(request, await token(request, "admin"));
});

test("CP-E2E-10 · sin caja abierta el mostrador pide abrirla", async ({ page }) => {
  await page.goto("/admin/mostrador");
  const abrir = page.getByRole("button", { name: /Abrir caja/ });
  await expect(abrir).toBeDisabled(); // the amount is always typed by the person
  await page.getByLabel("Efectivo en caja").fill(String(FONDO));
  await abrir.click();
  await expect(page.getByRole("button", { name: "Agregar Palito de Crema" })).toBeVisible();
});

test("CP-E2E-11 · venta en efectivo con vuelto y sin factura", async ({ page, request }) => {
  const palito = await producto(request, "Palito de Crema");
  const stockAntes = await stockEnvases(request, palito.idProducto);

  await page.goto("/admin/mostrador");
  await page.getByRole("button", { name: "Agregar Palito de Crema" }).click();
  await expect(page.getByRole("complementary", { name: "Ticket de la venta" })).toContainText("Palito de Crema");
  await page.getByRole("button", { name: /^Cobrar/ }).click();

  const cobro = page.getByRole("dialog", { name: "Cobrar" });
  await expect(cobro.getByRole("button", { name: /Efectivo/ })).toHaveAttribute("aria-pressed", "true");
  await cobro.getByLabel("Monto recibido").fill("1000");
  await expect(cobro.getByText(monto(200))).toBeVisible();
  // Without choosing "Factura" or "Sin factura" the sale is not recorded.
  await cobro.getByRole("button", { name: /Confirmar cobro/ }).click();
  await expect(cobro.getByText("Elegí si la venta se factura (F) o no (N).")).toBeVisible();
  await cobro.getByRole("button", { name: /^Sin factura/ }).click();
  await cobro.getByRole("button", { name: /Confirmar cobro/ }).click();

  const exito = page.getByRole("dialog", { name: "Venta registrada" });
  await expect(exito).toBeVisible();
  await expect(exito.getByText(monto(200))).toBeVisible();
  await exito.getByRole("button", { name: /Nueva venta/ }).click();

  expect(await stockEnvases(request, palito.idProducto)).toBe(stockAntes - 1);
});

test("CP-E2E-22 · los adicionales se venden con su propia cantidad", async ({ page, request }, info) => {
  // Read, not fixed: productos-stock.spec.ts changes this price.
  const { precioBase } = await producto(request, "Pote 1/2 Kg");
  await page.goto("/admin/mostrador");
  const ticket = page.getByRole("complementary", { name: "Ticket de la venta" });
  // Never alone, nor with a palito.
  await page.getByRole("button", { name: "Agregar Palito de Crema" }).click();
  await expect(page.getByRole("button", { name: "Agregar Cremora" })).toBeDisabled();
  await page.getByRole("button", { name: "Cantidad de Palito de Crema" }).click();
  const cantidad = page.getByRole("dialog", { name: "Palito de Crema" });
  await expect(cantidad.getByRole("button", { name: /Agregar al ticket/ })).toBeVisible();
  await expect(cantidad.getByText("Adicionales")).toHaveCount(0);
  // Esc closes the dialog, not the sale.
  await page.keyboard.press("Escape");
  await expect(cantidad).toBeHidden();
  await ticket.getByRole("button", { name: "Quitar Palito de Crema" }).click();

  await page.getByRole("button", { name: "Extras y cantidad de Pote 1/2 Kg" }).click();
  const extras = page.getByRole("dialog", { name: "Pote 1/2 Kg" });
  const cremora = extras.getByRole("group", { name: "Cantidad de Cremora" });
  for (let i = 0; i < 3; i++) await cremora.getByRole("button", { name: "Sumar unidad" }).click();
  await expect(extras.getByText(monto(precioBase + 3 * 200))).toBeVisible();
  await info.attach("extras", { body: await page.screenshot(), contentType: "image/png" });
  await extras.getByRole("button", { name: /Agregar al ticket/ }).click();
  // One more from its own tile joins the same line.
  await page.getByRole("button", { name: "Agregar Cremora" }).click();
  await expect(ticket.getByRole("listitem").filter({ hasText: "Cremora" })).toContainText("4");
  await expect(ticket.getByText(monto(precioBase + 4 * 200)).first()).toBeVisible();
  await info.attach("ticket", { body: await page.screenshot(), contentType: "image/png" });

  // By card, so the cash of the next test does not change.
  await page.getByRole("button", { name: /^Cobrar/ }).click();
  const cobro = page.getByRole("dialog", { name: "Cobrar" });
  await cobro.getByRole("button", { name: /Débito/ }).click();
  await cobro.getByRole("button", { name: /^Sin factura/ }).click();
  await cobro.getByRole("button", { name: /Confirmar cobro/ }).click();
  await expect(page.getByText(/Venta registrada/).first()).toBeVisible();
});

test("CP-E2E-12 · retiro y cierre de caja que cuadra", async ({ page }) => {
  await page.goto("/admin/caja");
  await expect(page.getByText(monto(FONDO + PALITO)).first()).toBeVisible();

  await page.getByRole("button", { name: "Retiro" }).click();
  const retiro = page.getByRole("dialog", { name: "Retiro de efectivo" });
  await retiro.getByLabel("Monto").fill(String(RETIRO));
  await retiro.getByLabel("Motivo").fill("Pago a proveedor (prueba E2E)");
  await retiro.getByRole("button", { name: "Registrar retiro" }).click();
  await expect(retiro).toBeHidden();
  const esperado = FONDO + PALITO - RETIRO;
  await expect(page.getByText(monto(esperado)).first()).toBeVisible();
  await expect(page.getByText("Pago a proveedor (prueba E2E)")).toBeVisible();

  await page.getByRole("button", { name: "Cerrar caja" }).click();
  const cierre = page.getByRole("dialog", { name: "Cerrar caja" });
  // A wrong count asks for an explanation.
  await cierre.getByLabel("Efectivo contado").fill(String(esperado - 100));
  await expect(cierre.getByText("Falta", { exact: true })).toBeVisible();
  await expect(cierre.getByLabel("Explicá la diferencia (obligatorio)")).toBeVisible();
  await expect(cierre.getByRole("button", { name: "Cerrar caja" })).toBeDisabled();
  // The right count closes it.
  await cierre.getByLabel("Efectivo contado").fill(String(esperado));
  await expect(cierre.getByText("Cuadra", { exact: true })).toBeVisible();
  await cierre.getByRole("button", { name: "Cerrar caja" }).click();

  const resumen = page.getByRole("paragraph").filter({ hasText: /^Caja cerrada$/ }).locator("..");
  await expect(resumen).toContainText(`contado`);
  await expect(resumen.getByText(monto(esperado)).first()).toBeVisible();
  await expect(page.getByText("La caja está cerrada")).toBeVisible();
});
