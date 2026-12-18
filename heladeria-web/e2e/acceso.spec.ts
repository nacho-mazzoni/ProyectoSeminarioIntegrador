import { expect, test } from "@playwright/test";
import { API_URL, USUARIOS, auth, iniciarSesion, token } from "./support/entorno";

// CP-E2E-04..07 (plan_pruebas.md): login and permissions by role.

test("CP-E2E-04 · una contraseña incorrecta no inicia sesión", async ({ page }) => {
  await iniciarSesion(page, USUARIOS.cliente.email, "no-es-la-clave");
  await expect(page.locator("[data-sonner-toast]").first()).toBeVisible();
  await expect(page).toHaveURL(/\/login$/);
  expect(await page.evaluate(() => localStorage.getItem("token"))).toBeNull();
});

test.describe("con la sesión del cliente", () => {
  test.use({ storageState: USUARIOS.cliente.estado });

  test("CP-E2E-05 · el cliente no ve el backoffice", async ({ page }) => {
    await page.goto("/admin/pedidos");
    await expect(page.getByRole("heading", { name: "Sin permisos" })).toBeVisible();
  });
});

test("CP-E2E-06 · la API rechaza al cliente en rutas del staff", async ({ request }) => {
  const t = await token(request, "cliente");
  for (const ruta of ["/admin/pedidos", "/caja/turno-actual", "/mostrador/gustos-pendientes", "/admin/jornadas"]) {
    const res = await request.get(`${API_URL}${ruta}`, { headers: auth(t) });
    expect(res.status(), ruta).toBe(403);
  }
  const sinToken = await request.get(`${API_URL}/admin/pedidos`);
  expect([401, 403]).toContain(sinToken.status());
});

test.describe("con la sesión del administrador", () => {
  test.use({ storageState: USUARIOS.admin.estado });

  test("CP-E2E-07 · el administrador no puede comprar en la tienda", async ({ page }) => {
    await page.goto("/cart");
    await expect(page.getByRole("link", { name: "Ir al Panel de Control" })).toBeVisible();
  });
});
