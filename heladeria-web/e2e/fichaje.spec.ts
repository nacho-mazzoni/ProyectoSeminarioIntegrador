import { expect, test } from "@playwright/test";
import { USUARIOS } from "./support/entorno";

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
