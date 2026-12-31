import { expect, test } from "@playwright/test";
import { API_URL, USUARIOS, auth, cerrarCajaSiEstaAbierta, token } from "./support/entorno";

// CP-E2E-13 (plan_pruebas.md): clocking in and out from the back office header.
test.use({ storageState: USUARIOS.admin.estado });

test("CP-E2E-13 · el personal empieza y termina su turno", async ({ page }) => {
  await page.goto("/admin");
  const enTurno = page.getByRole("button", { name: /En turno/ });
  const empezar = page.getByRole("button", { name: "Empezar turno" });
  await expect(enTurno.or(empezar)).toBeVisible();
  if (await enTurno.isVisible()) {
    // A previous run left it open: close it first.
    await enTurno.click();
    await page.getByRole("button", { name: "Terminar turno" }).click();
  }

  await empezar.click();
  await expect(enTurno).toBeVisible();

  await enTurno.click();
  const confirmar = page.getByRole("alertdialog", { name: "¿Terminar tu turno?" });
  // Ending asks first; "Seguir trabajando" keeps it open.
  await confirmar.getByRole("button", { name: "Seguir trabajando" }).click();
  await expect(enTurno).toBeVisible();

  await enTurno.click();
  await confirmar.getByRole("button", { name: "Terminar turno" }).click();
  await expect(empezar).toBeVisible();
});

test("CP-E2E-23 · abrir la caja empieza el turno y cerrar sesión lo termina", async ({ page, request }) => {
  const headers = auth(await token(request, "admin"));
  const jornada = () => request.get(`${API_URL}/jornadas/actual`, { headers });
  await cerrarCajaSiEstaAbierta(request, await token(request, "admin"));
  await request.post(`${API_URL}/jornadas/salida-al-cerrar-sesion`, { headers });

  await page.goto("/admin/mostrador");
  await expect(page.getByRole("button", { name: "Empezar turno" })).toBeVisible();
  await page.getByLabel("Efectivo en caja").fill("1000");
  await page.getByRole("button", { name: /Abrir caja/ }).click();
  await expect(page.getByRole("button", { name: /En turno/ })).toBeVisible();

  await page.getByRole("button", { name: "Cerrar sesión" }).click();
  await expect(page.getByText(/Turno terminado/)).toBeVisible();
  expect((await jornada()).status()).toBe(204);
  expect((await request.get(`${API_URL}/caja/turno-actual`, { headers })).status(), "la caja sigue abierta").toBe(200);
  await cerrarCajaSiEstaAbierta(request, await token(request, "admin"));
});
