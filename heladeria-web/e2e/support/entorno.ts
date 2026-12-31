import { expect, type APIRequestContext, type Page } from "@playwright/test";

export const BASE_URL = process.env.E2E_BASE_URL ?? "http://localhost:3100";
export const API_URL = process.env.E2E_API_URL ?? "http://localhost:8180/api";

/** Demo users loaded by db/seed (V1_1__datos_demo.sql). */
export const USUARIOS = {
  admin: { email: "admin@heladeria.com", password: "admin123", estado: "e2e/.auth/admin.json" },
  cliente: { email: "cliente@test.com", password: "password123", estado: "e2e/.auth/cliente.json" },
} as const;

/** Logs in through the API and returns the JWT (for setup and checks that do not need the screen). */
export async function token(request: APIRequestContext, usuario: keyof typeof USUARIOS): Promise<string> {
  const { email, password } = USUARIOS[usuario];
  const res = await request.post(`${API_URL}/auth/login`, { data: { email, password } });
  expect(res.ok(), `login de ${email}`).toBeTruthy();
  return (await res.json()).token;
}

export function auth(t: string) {
  return { Authorization: `Bearer ${t}` };
}

export interface ProductoApi {
  idProducto: number;
  nombre: string;
  stockEnvases: number;
}

export async function producto(request: APIRequestContext, nombre: string): Promise<ProductoApi> {
  const res = await request.get(`${API_URL}/productos`);
  expect(res.ok()).toBeTruthy();
  const body = await res.json();
  const lista: ProductoApi[] = Array.isArray(body) ? body : body.content;
  const p = lista.find((x) => x.nombre === nombre);
  expect(p, `producto "${nombre}" en los datos de demo`).toBeTruthy();
  return p!;
}

export async function stockEnvases(request: APIRequestContext, idProducto: number): Promise<number> {
  const res = await request.get(`${API_URL}/productos/${idProducto}`);
  expect(res.ok()).toBeTruthy();
  return (await res.json()).stockEnvases;
}

/** Orders one "Pote 1/2 Kg" through the API, to be paid with Mercado Pago. */
export async function pedirConMercadoPago(request: APIRequestContext, idProducto: number): Promise<number> {
  const res = await request.post(`${API_URL}/pedidos`, {
    headers: auth(await token(request, "cliente")),
    data: { metodoEntrega: "retiro", metodoPago: "mercado_pago", detalles: [{ idProducto, cantidad: 1, idsSabor: [1] }] },
  });
  expect(res.ok(), await res.text()).toBeTruthy();
  const body = await res.json();
  return body.idPedido ?? body.pedido?.idPedido;
}

/**
 * What Mercado Pago does when a payment ends: it calls the webhook. The e2e profile's simulated gateway
 * reads payment id N as "order N approved" and -N as "order N rejected".
 */
export async function notificarPagoMP(request: APIRequestContext, idPedido: number, aprobado = true) {
  const res = await request.post(`${API_URL}/pagos/notificacion`, {
    data: { type: "payment", data: { id: String(aprobado ? idPedido : -idPedido) } },
  });
  expect(res.status(), "webhook de Mercado Pago").toBe(200);
}

/** Opens the till if needed: the online store only takes orders with it open. */
export async function abrirCajaSiEstaCerrada(request: APIRequestContext, t: string) {
  const actual = await request.get(`${API_URL}/caja/turno-actual`, { headers: auth(t) });
  if (actual.status() === 200) return;
  const res = await request.post(`${API_URL}/caja/turnos`, { headers: auth(t), data: { fondoInicial: 1000 } });
  expect(res.ok(), "apertura de la caja").toBeTruthy();
}

/** Leaves the till closed (a previous run that failed halfway can leave it open). */
export async function cerrarCajaSiEstaAbierta(request: APIRequestContext, t: string) {
  const res = await request.get(`${API_URL}/caja/turno-actual`, { headers: auth(t) });
  if (res.status() === 204) return;
  expect(res.ok()).toBeTruthy();
  const turno = await res.json();
  const cierre = await request.post(`${API_URL}/caja/turno-actual/cierre`, {
    headers: auth(t),
    data: { efectivoContado: turno.efectivoEsperado, notas: "Cierre automático de las pruebas E2E" },
  });
  expect(cierre.ok(), "cierre de la caja que quedó abierta").toBeTruthy();
}

/** Money as the screens show it ($ 10.800), without depending on the exact spacing of the locale. */
export function monto(n: number): RegExp {
  const miles = Math.trunc(n).toString().replace(/\B(?=(\d{3})+(?!\d))/g, ".");
  return new RegExp(`\\$\\s?${miles.replace(/\./g, "\\.")}(,00)?(?!\\d)`);
}

export async function iniciarSesion(page: Page, email: string, password: string) {
  await page.goto("/login");
  await page.getByLabel("Email").fill(email);
  await page.getByLabel("Contraseña").fill(password);
  await page.getByRole("button", { name: "Iniciar sesión" }).click();
}
