import { expect, test } from "@playwright/test";
import { producto } from "./support/entorno";

// CP-E2E-01..03 (plan_pruebas.md): the store without a session.

test("CP-E2E-01 · el catálogo muestra los productos de la heladería", async ({ page }) => {
  await page.goto("/catalog");
  await expect(page.getByText("Pote 1/2 Kg").first()).toBeVisible();
  await expect(page.getByText("Palito de Crema").first()).toBeVisible();
});

test("CP-E2E-02 · sin sesión, el detalle invita a iniciar sesión para comprar", async ({ page, request }) => {
  const pote = await producto(request, "Pote 1/2 Kg");
  await page.goto(`/products/${pote.idProducto}`);
  await expect(page.getByRole("heading", { name: "Pote 1/2 Kg" })).toBeVisible();
  await expect(page.getByRole("button", { name: "Chocolate", exact: true })).toBeVisible();
  await expect(page.getByText("Iniciá sesión para agregar productos al carrito")).toBeVisible();
  await expect(page.getByRole("button", { name: "Agregar al carrito" })).toHaveCount(0);
});

test("CP-E2E-03 · una ruta inexistente muestra la página 404 de la marca", async ({ page }) => {
  const res = await page.goto("/esta-pagina-no-existe");
  expect(res?.status()).toBe(404);
  await expect(page.getByRole("heading", { name: "Esta página se derritió" })).toBeVisible();
});
