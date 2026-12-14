import { api } from "@/services/api";
import { claveVapidABytes } from "@/lib/avisos-cliente";

/**
 * Notificaciones push del navegador (plan_avisos_cliente.md, fase 4). Necesitan un contexto seguro:
 * HTTPS o http://localhost. Con http://192.168.x.x el navegador no las permite.
 */
export type EstadoPush = "no-soportado" | "bloqueado" | "activo" | "inactivo";

export function pushSoportado(): boolean {
  return typeof window !== "undefined"
    && window.isSecureContext
    && "serviceWorker" in navigator
    && "PushManager" in window
    && "Notification" in window;
}

async function registro(): Promise<ServiceWorkerRegistration | undefined> {
  return navigator.serviceWorker.getRegistration("/");
}

export async function estadoPush(): Promise<EstadoPush> {
  if (!pushSoportado()) return "no-soportado";
  if (Notification.permission === "denied") return "bloqueado";
  const reg = await registro();
  const sub = await reg?.pushManager.getSubscription();
  return sub && Notification.permission === "granted" ? "activo" : "inactivo";
}

/** Pide permiso (solo cuando la persona toca el botón), suscribe este navegador y lo guarda en la API. */
export async function activarPush(clavePublica: string): Promise<void> {
  if (!pushSoportado()) throw new Error("Este navegador no permite notificaciones.");
  const permiso = await Notification.requestPermission();
  if (permiso !== "granted") {
    throw new Error(permiso === "denied"
      ? "Bloqueaste las notificaciones. Podés habilitarlas desde la configuración del navegador."
      : "No activaste las notificaciones.");
  }
  const reg = await navigator.serviceWorker.register("/sw.js", { scope: "/" });
  await navigator.serviceWorker.ready;
  const clave = claveVapidABytes(clavePublica);
  let sub = await reg.pushManager.getSubscription();
  if (sub) {
    // Si cambiaron las claves del servidor, la suscripción vieja ya no sirve.
    const actual = sub.options.applicationServerKey;
    const bytes = actual ? new Uint8Array(actual) : null;
    const misma = !!bytes && bytes.length === clave.length && bytes.every((b, i) => b === clave[i]);
    if (!misma) {
      await sub.unsubscribe();
      sub = null;
    }
  }
  if (!sub) {
    sub = await reg.pushManager.subscribe({ userVisibleOnly: true, applicationServerKey: clave });
  }
  await api.clientes.suscribirPush(sub.toJSON());
}

export async function desactivarPush(): Promise<void> {
  if (!pushSoportado()) return;
  const sub = await (await registro())?.pushManager.getSubscription();
  if (!sub) return;
  await api.clientes.desuscribirPush(sub.endpoint).catch(() => { /* se borra igual en el navegador */ });
  await sub.unsubscribe();
}
