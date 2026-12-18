import { API_URL, BASE_URL } from "./support/entorno";

/** Waits for the E2E stack (the API runs the Flyway migrations on start, which takes a while). */
export default async function globalSetup() {
  const limite = Date.now() + 180_000;
  const pendientes = [`${API_URL}/categorias`, BASE_URL];
  while (pendientes.length > 0) {
    try {
      const res = await fetch(pendientes[0]);
      if (res.ok) {
        pendientes.shift();
        continue;
      }
    } catch {
      // not up yet
    }
    if (Date.now() > limite) {
      throw new Error(
        `No responde ${pendientes[0]}. ¿Levantaste el entorno? (npm run e2e:stack, desde heladeria-web)`,
      );
    }
    await new Promise((r) => setTimeout(r, 2_000));
  }
}
