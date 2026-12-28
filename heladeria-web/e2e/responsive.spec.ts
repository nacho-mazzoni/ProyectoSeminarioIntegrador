import { expect, test, type Page } from "@playwright/test";
import { USUARIOS } from "./support/entorno";

// The staff works on a tablet and the customers on a phone: no screen may scroll sideways.
const TAMANIOS = {
  "tablet horizontal": { width: 1180, height: 740 },
  "tablet vertical": { width: 768, height: 954 },
  celular: { width: 360, height: 640 },
};

async function sinDesborde(page: Page, rutas: string[]) {
  for (const ruta of rutas) {
    await page.goto(ruta);
    await expect(page.getByRole("heading").first()).toBeAttached();
    // Not "networkidle": the panel keeps a live connection for the order notices.
    await expect(page.locator(".animate-pulse")).toHaveCount(0);
    await page.waitForTimeout(400);
    const sobra = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth);
    expect(sobra, `${ruta} se desborda a lo ancho`).toBeLessThanOrEqual(0);
  }
}

test.describe("panel", () => {
  test.use({ storageState: USUARIOS.admin.estado });
  for (const [nombre, viewport] of Object.entries(TAMANIOS)) {
    test(`CP-E2E-16 · el panel entra en ${nombre}`, async ({ page }) => {
      await page.setViewportSize(viewport);
      await sinDesborde(page, ["/admin", "/admin/mostrador", "/admin/caja", "/admin/sabores", "/admin/facturas", "/admin/productos", "/admin/usuarios"]);
    });
  }
});

test.describe("tienda", () => {
  test.use({ storageState: USUARIOS.cliente.estado, viewport: TAMANIOS.celular });
  test("CP-E2E-17 · la tienda entra en el celular y el carrito muestra el subtotal arriba del botón", async ({ page }) => {
    await sinDesborde(page, ["/", "/catalog", "/sabores", "/orders", "/account"]);

    await page.goto("/products/1");
    await page.getByRole("button", { name: /^Chocolate/ }).click();
    await page.getByRole("button", { name: /Agregar al carrito/ }).click();
    await page.getByRole("button", { name: /^Carrito/ }).click();
    const carrito = page.getByRole("dialog", { name: "Tu carrito" });
    const subtotal = await carrito.getByText("Subtotal").boundingBox();
    const boton = await carrito.getByRole("link", { name: "Revisar pedido" }).boundingBox();
    expect(subtotal!.y).toBeLessThan(boton!.y);
  });
});
