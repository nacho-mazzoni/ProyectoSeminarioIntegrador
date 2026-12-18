import { expect, test as setup } from "@playwright/test";
import { USUARIOS, iniciarSesion } from "./support/entorno";

// Logs in once per role through the real login screen and keeps the session (JWT in localStorage).

setup("sesión del administrador", async ({ page }) => {
  await iniciarSesion(page, USUARIOS.admin.email, USUARIOS.admin.password);
  await expect(page).toHaveURL(/\/admin$/);
  await page.context().storageState({ path: USUARIOS.admin.estado });
});

setup("sesión del cliente", async ({ page }) => {
  await iniciarSesion(page, USUARIOS.cliente.email, USUARIOS.cliente.password);
  await expect(page).toHaveURL(/\/account$/);
  await page.context().storageState({ path: USUARIOS.cliente.estado });
});
