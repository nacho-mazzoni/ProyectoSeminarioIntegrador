import type {
  AuthResponse,
  UsuarioResponse,
  ProductoResponse,
  CategoriaResponse,
  SaborResponse,
  AdicionalResponse,
  ZonaEnvioResponse,
  DireccionResponse,
  PedidoResponse,
  DashboardStatsResponse,
  IngresoMensual,
  ProductoRequest,
  SaborRequest,
  ProduccionRequest,
  AjusteStockRequest,
  MovimientoStockResponse,
  PaginaResponse,
  AdicionalRequest,
  CategoriaRequest,
  ZonaRequest,
  CambioEstadoRequest,
  Promocion,
  RolResponse,
  UsuarioRequest,
  CheckoutResponse,
  DatosTransferencia,
  ReporteDashboardResponse,
  ReporteIngresosResponse,
  CanalVenta,
  VentaMostradorRequest,
  ResumenCajaResponse,
  GustoPendienteResponse,
  RegistroGustosRequest,
  TurnoCajaResponse,
  AvisoPedido,
  AvisosClienteResponse,
  AvisosConfig,
  TipoAvisoCliente,
  ComprobanteResponse,
  ComprobanteEstado,
  FacturacionEstadoResponse,
  ReceptorRequest,
  JornadaResponse,
  TiendaOnline,
  JornadaRequest,
} from "@/lib/types";
import { crearParserSse, type EventoSse } from "@/lib/avisos-utils";

const API = process.env.NEXT_PUBLIC_API_URL!;

function authHeaders(): Record<string, string> {
  const token = typeof window !== "undefined" ? localStorage.getItem("token") : null;
  return {
    "Content-Type": "application/json",
    ...(token ? { Authorization: `Bearer ${token}` } : {}),
  };
}

export class ApiError extends Error {
  fieldErrors: Record<string, string>

  constructor(message: string, fieldErrors: Record<string, string> = {}) {
    super(message)
    this.name = "ApiError"
    this.fieldErrors = fieldErrors
  }
}

const REQUEST_TIMEOUT_MS = 15_000;

/** fetch with a timeout so a stalled backend never leaves a button spinning forever. */
async function http(input: string, init: RequestInit = {}): Promise<Response> {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), REQUEST_TIMEOUT_MS);
  try {
    return await fetch(input, { ...init, signal: controller.signal });
  } catch (e) {
    if (e instanceof DOMException && e.name === "AbortError") {
      throw new ApiError("El servidor tardó demasiado en responder. Probá de nuevo.");
    }
    throw new ApiError("No se pudo conectar con el servidor. Revisá tu conexión.");
  } finally {
    clearTimeout(timer);
  }
}

async function handleError(res: Response): Promise<never> {
  if (res.status === 401) {
    localStorage.removeItem("token");
  }
  const err = await res.json().catch(() => ({}));
  const fieldErrors = err.errors && !Array.isArray(err.errors) && typeof err.errors === "object" ? err.errors : {};
  // ErrorResponse carries the reason in `message` ("error" is just "Bad Request"); some controllers only send `error`.
  const message = err.message || err.error || (Array.isArray(err.errors) ? err.errors.join(", ") : null) || res.statusText;
  throw new ApiError(message || "Error de red", fieldErrors);
}

async function getPublic<T>(path: string): Promise<T> {
  const res = await http(`${API}${path}`, {
    headers: { "Content-Type": "application/json" },
  });
  if (!res.ok) await handleError(res);
  return res.json();
}

/** Builds "?a=1&b=2" skipping empty values. */
function query(params: Record<string, string | number | undefined | null>): string {
  const search = new URLSearchParams();
  for (const [key, value] of Object.entries(params)) {
    if (value !== undefined && value !== null && value !== "") search.set(key, String(value));
  }
  const s = search.toString();
  return s ? `?${s}` : "";
}

async function getAuth<T>(path: string): Promise<T> {
  const res = await http(`${API}${path}`, { headers: authHeaders() });
  if (!res.ok) await handleError(res);
  return res.json();
}

/** Login and sign-up: never send an old session, or the server rejects the request before looking at it. */
async function postPublic<T>(path: string, body: unknown): Promise<T> {
  const res = await http(`${API}${path}`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
  });
  if (!res.ok) await handleError(res);
  return res.json();
}

async function postAuth<T>(path: string, body: unknown): Promise<T> {
  const res = await http(`${API}${path}`, {
    method: "POST",
    headers: authHeaders(),
    body: JSON.stringify(body),
  });
  if (!res.ok) await handleError(res);
  return res.json();
}

/** POST whose answer has no body (204). */
async function postAuthVoid(path: string, body: unknown): Promise<void> {
  const res = await http(`${API}${path}`, { method: "POST", headers: authHeaders(), body: JSON.stringify(body) });
  if (!res.ok) await handleError(res);
}

/** GET that answers 204 when there is nothing to return. */
async function getAuthOrNull<T>(path: string): Promise<T | null> {
  const res = await http(`${API}${path}`, { headers: authHeaders() });
  if (res.status === 204) return null;
  if (!res.ok) await handleError(res);
  return res.json();
}

async function putAuth<T>(path: string, body: unknown): Promise<T> {
  const res = await http(`${API}${path}`, {
    method: "PUT",
    headers: authHeaders(),
    body: JSON.stringify(body),
  });
  if (!res.ok) await handleError(res);
  return res.json();
}

async function delAuth(path: string): Promise<void> {
  const res = await http(`${API}${path}`, { method: "DELETE", headers: authHeaders() });
  if (!res.ok) await handleError(res);
}

async function patchAuth<T>(path: string, body?: unknown): Promise<T> {
  const res = await http(`${API}${path}`, { method: "PATCH", headers: authHeaders(), ...(body === undefined ? {} : { body: JSON.stringify(body) }) });
  if (!res.ok) await handleError(res);
  return res.status === 204 ? (undefined as T) : res.json();
}

export const api = {
  auth: {
    login: (email: string, password: string) =>
      postPublic<AuthResponse>("/auth/login", { email, password }),
    register: (data: { email: string; password: string; telefono?: string }) =>
      postPublic<AuthResponse>("/auth/register", data),
    me: () => getAuth<UsuarioResponse>("/auth/me"),
  },
  productos: {
    listar: () => getPublic<ProductoResponse[]>("/productos"),
    obtener: (id: number) => getPublic<ProductoResponse>(`/productos/${id}`),
  },
  categorias: {
    listar: () => getPublic<CategoriaResponse[]>("/categorias"),
  },
  sabores: {
    listar: () => getPublic<SaborResponse[]>("/sabores"),
    /** Los disponibles, del más pedido al menos pedido. */
    masPedidos: (limite: number) => getPublic<SaborResponse[]>(`/sabores/mas-pedidos?limite=${limite}`),
  },
  adicionales: {
    listar: () => getPublic<AdicionalResponse[]>("/adicionales"),
  },
  zonas: {
    listar: () => getPublic<ZonaEnvioResponse[]>("/zonas-envio"),
  },
  promociones: {
    listar: () => getPublic<Promocion[]>("/promociones"),
    validar: (codigo: string) => getPublic<Promocion>(`/promociones/${codigo}`),
  },
  clientes: {
    /** El teléfono también es el WhatsApp: la API lo normaliza y rechaza los que no puede leer. */
    actualizar: (data: { email: string; telefono?: string; aceptaAvisosEmail?: boolean; aceptaWhatsapp?: boolean }) =>
      putAuth<UsuarioResponse>("/clientes", data),
    /** Suscripción Web Push de este navegador (PushSubscription.toJSON()). */
    suscribirPush: (suscripcion: PushSubscriptionJSON) => postAuthVoid("/clientes/push-suscripciones", suscripcion),
    desuscribirPush: (endpoint: string) => postAuthVoid("/clientes/push-suscripciones/baja", { endpoint }),
    /** The server closes every open session; the new token keeps this browser logged in. */
    cambiarPassword: async (data: { passwordActual: string; passwordNueva: string }) => {
      const { token } = await putAuth<{ token: string }>("/clientes/password", data);
      localStorage.setItem("token", token);
    },
    eliminarCuenta: () => delAuth("/clientes/cuenta"),
  },
  direcciones: {
    listar: () => getAuth<DireccionResponse[]>("/direcciones"),
    crear: (data: {
      calle: string
      numero: string
      ciudad: string
      referencia?: string
      idZona: number
    }) => postAuth<DireccionResponse>("/direcciones", data),
    eliminar: (id: number) => delAuth(`/direcciones/${id}`),
  },
  pedidos: {
    listar: () => getAuth<PedidoResponse[]>("/pedidos"),
    /** Cuenta para transferir, o null si la tienda no recibe transferencias. */
    transferencia: () => getAuthOrNull<DatosTransferencia>("/pedidos/transferencia"),
    crear: (data: {
      metodoEntrega: string
      idDireccion?: number
      codigoPromocion?: string
      metodoPago?: string
      detalles: {
        idProducto?: number
        idAdicional?: number
        cantidad: number
        idsSabor?: number[]
      }[]
    }) => postAuth<CheckoutResponse>("/pedidos", data),
      cancelar: (id: number) => patchAuth<PedidoResponse>(`/pedidos/${id}/cancelar`),
    /** "Ya transferí": alerts the shop so somebody checks the account. */
    avisarTransferencia: (id: number) => postAuth<PedidoResponse>(`/pedidos/${id}/transferencia-avisada`, {}),
    /** The customer's authorized receipts of one of their orders. */
    comprobantes: (id: number) => getAuth<ComprobanteResponse[]>(`/pedidos/${id}/comprobantes`),
    obtener: (id: number) => getAuth<PedidoResponse>(`/pedidos/${id}`),
  },
  admin: {
    productos: {
      listar: () => getAuth<ProductoResponse[]>("/admin/productos"),
      crear: (data: ProductoRequest) => postAuth<ProductoResponse>("/admin/productos", data),
      actualizar: (id: number, data: ProductoRequest) =>
        putAuth<ProductoResponse>(`/admin/productos/${id}`, data),
      eliminar: (id: number) => delAuth(`/admin/productos/${id}`),
      cambiarDisponibilidad: (id: number, activo: boolean) =>
        patchAuth<ProductoResponse>(`/admin/productos/${id}/disponibilidad?activo=${activo}`),
    },
    pedidos: {
      listar: (estado?: string, canal?: CanalVenta) =>
        getAuth<PedidoResponse[]>(`/admin/pedidos${query({ estado, canal })}`),
      obtener: (id: number) => getAuth<PedidoResponse>(`/admin/pedidos/${id}`),
      cambiarEstado: (id: number, data: CambioEstadoRequest) =>
        putAuth<PedidoResponse>(`/admin/pedidos/${id}/estado`, data),
      /** Takes an online order: its alert goes off everywhere (a paid one also starts preparing). */
      tomar: (id: number) => postAuth<PedidoResponse>(`/admin/pedidos/${id}/tomar`, {}),
      /** The transfer the customer announced is not in the account yet: tells them and stops the alert. */
      transferenciaNoVista: (id: number) => postAuth<PedidoResponse>(`/admin/pedidos/${id}/transferencia-no-vista`, {}),
      /** Customer alerts of the order (e-mail, push, WhatsApp) and the customer's WhatsApp. */
      avisos: (id: number) => getAuth<AvisosClienteResponse>(`/admin/pedidos/${id}/avisos`),
      /** Records that a staff member opened WhatsApp to tell the customer. */
      avisoWhatsapp: (id: number, tipo: TipoAvisoCliente) =>
        postAuth<AvisosClienteResponse>(`/admin/pedidos/${id}/avisos/whatsapp`, { tipo }),
      /** A staff member chooses whether a paid order is invoiced (true) or not (false). */
      facturacion: (id: number, facturar: boolean, receptor?: ReceptorRequest) =>
        postAuth<PedidoResponse>(`/admin/pedidos/${id}/facturacion`, { facturar, ...(receptor ? { receptor } : {}) }),
      /** Receipts of the order (invoice and credit note) with what is needed to print them. */
      comprobantes: (id: number) => getAuth<ComprobanteResponse[]>(`/admin/pedidos/${id}/comprobantes`),
    },
    facturas: {
      listar: (estado?: ComprobanteEstado, desde?: string, hasta?: string) =>
        getAuth<ComprobanteResponse[]>(`/admin/facturas${query({ estado, desde, hasta })}`),
      estado: () => getAuth<FacturacionEstadoResponse>("/admin/facturas/estado"),
      reintentar: (id: number, receptor?: ReceptorRequest) =>
        postAuth<ComprobanteResponse>(`/admin/facturas/${id}/reintentar`, receptor ?? {}),
    },
    sabores: {
      listar: () => getAuth<SaborResponse[]>("/admin/sabores"),
      crear: (data: SaborRequest) => postAuth<SaborResponse>("/admin/sabores", data),
      actualizar: (id: number, data: SaborRequest) =>
        putAuth<SaborResponse>(`/admin/sabores/${id}`, data),
      eliminar: (id: number) => delAuth(`/admin/sabores/${id}`),
      cargarProduccion: (id: number, data: ProduccionRequest) =>
        postAuth<SaborResponse>(`/admin/sabores/${id}/produccion`, data),
      registrarAjuste: (id: number, data: AjusteStockRequest) =>
        postAuth<SaborResponse>(`/admin/sabores/${id}/ajustes`, data),
      movimientos: (id: number, page = 0, size = 10) =>
        getAuth<PaginaResponse<MovimientoStockResponse>>(
          `/admin/sabores/${id}/movimientos${query({ page, size })}`,
        ),
    },
    adicionales: {
      listar: () => getAuth<AdicionalResponse[]>("/admin/adicionales"),
      crear: (data: AdicionalRequest) => postAuth<AdicionalResponse>("/admin/adicionales", data),
      actualizar: (id: number, data: AdicionalRequest) =>
        putAuth<AdicionalResponse>(`/admin/adicionales/${id}`, data),
      eliminar: (id: number) => delAuth(`/admin/adicionales/${id}`),
    },
    categorias: {
      listar: () => getAuth<CategoriaResponse[]>("/admin/categorias"),
      crear: (data: CategoriaRequest) => postAuth<CategoriaResponse>("/admin/categorias", data),
      actualizar: (id: number, data: CategoriaRequest) =>
        putAuth<CategoriaResponse>(`/admin/categorias/${id}`, data),
      eliminar: (id: number) => delAuth(`/admin/categorias/${id}`),
    },
    zonas: {
      listar: () => getAuth<ZonaEnvioResponse[]>("/admin/zonas-envio"),
      crear: (data: ZonaRequest) => postAuth<ZonaEnvioResponse>("/admin/zonas-envio", data),
      actualizar: (id: number, data: ZonaRequest) =>
        putAuth<ZonaEnvioResponse>(`/admin/zonas-envio/${id}`, data),
      eliminar: (id: number) => delAuth(`/admin/zonas-envio/${id}`),
    },
    usuarios: {
      listar: () => getAuth<UsuarioResponse[]>("/admin/usuarios"),
      roles: () => getAuth<RolResponse[]>("/admin/roles"),
      crear: (data: UsuarioRequest) => postAuth<UsuarioResponse>("/admin/usuarios", data),
      actualizar: (id: number, data: UsuarioRequest) => putAuth<UsuarioResponse>(`/admin/usuarios/${id}`, data),
      actualizarRol: (id: number, idRol: number) =>
        putAuth<UsuarioResponse>(`/admin/usuarios/${id}/rol`, { idRol }),
      toggleActivo: (id: number) =>
        putAuth<UsuarioResponse>(`/admin/usuarios/${id}/activo`, {}),
    },
    promociones: {
      listar: () => getAuth<Promocion[]>("/admin/promociones"),
      crear: (data: {
        codigo: string; descripcion?: string; porcDesc: number;
        activa?: boolean; fechaInicio?: string; fechaFin?: string;
      }) => postAuth<Promocion>("/admin/promociones", data),
      actualizar: (id: number, data: {
        codigo: string; descripcion?: string; porcDesc: number;
        activa?: boolean; fechaInicio?: string; fechaFin?: string;
      }) => putAuth<Promocion>(`/admin/promociones/${id}`, data),
      eliminar: (id: number) => delAuth(`/admin/promociones/${id}`),
    },
    dashboard: {
      stats: (canal?: CanalVenta) =>
        getAuth<DashboardStatsResponse>(`/admin/dashboard/stats${query({ canal })}`),
      ingresosMensuales: (meses = 6, canal?: CanalVenta) =>
        getAuth<IngresoMensual[]>(`/admin/dashboard/ingresos-mensuales${query({ meses, canal })}`),
    },
  },
  reportes: {
    dashboard: (canal?: CanalVenta) =>
      getAuth<ReporteDashboardResponse>(`/admin/reportes/dashboard${query({ canal })}`),
    ingresos: (desde?: string, hasta?: string, canal?: CanalVenta) =>
      getAuth<ReporteIngresosResponse>(`/admin/reportes/ingresos${query({ desde, hasta, canal })}`),
    /** The current business day: from the opening of the till to its close, even after midnight. */
    ingresosDelDia: (canal?: CanalVenta) =>
      getAuth<ReporteIngresosResponse>(`/admin/reportes/ingresos${query({ periodo: "dia", canal })}`),
  },
  /** Turnos de caja: los importes siempre los tipea la persona. */
  /** Staff time clock (server time). */
  jornadas: {
    /** The person's open period, or null if they have not clocked in. */
    actual: () => getAuthOrNull<JornadaResponse>("/jornadas/actual"),
    entrada: () => postAuth<JornadaResponse>("/jornadas/entrada", {}),
    salida: () => postAuth<JornadaResponse>("/jornadas/salida", {}),
    /** Logging out: ends the open shift, or null when there was none. */
    salidaAlCerrarSesion: async (): Promise<JornadaResponse | null> => {
      const res = await http(`${API}/jornadas/salida-al-cerrar-sesion`, { method: "POST", headers: authHeaders() });
      if (res.status === 204) return null;
      if (!res.ok) await handleError(res);
      return res.json();
    },
    mias: (desde?: string, hasta?: string) => getAuth<JornadaResponse[]>(`/jornadas/mias${query({ desde, hasta })}`),
    /** Everyone's periods (administrators). */
    listar: (desde?: string, hasta?: string, idUsuario?: number) =>
      getAuth<JornadaResponse[]>(`/admin/jornadas${query({ desde, hasta, idUsuario })}`),
    cargar: (data: JornadaRequest) => postAuth<JornadaResponse>("/admin/jornadas", data),
    corregir: (id: number, data: JornadaRequest) => putAuth<JornadaResponse>(`/admin/jornadas/${id}`, data),
  },
  caja: {
    /** Turno abierto, o null si la caja está cerrada. */
    turnoActual: () => getAuthOrNull<TurnoCajaResponse>("/caja/turno-actual"),
    abrir: (fondoInicial: number) => postAuth<TurnoCajaResponse>("/caja/turnos", { fondoInicial }),
    retirar: (monto: number, motivo: string) =>
      postAuth<TurnoCajaResponse>("/caja/turno-actual/retiros", { monto, motivo }),
    cerrar: (efectivoContado: number, notas?: string) =>
      postAuth<TurnoCajaResponse>("/caja/turno-actual/cierre", { efectivoContado, notas }),
    /** Historial (solo administrador). */
    historial: (desde?: string, hasta?: string) =>
      getAuth<TurnoCajaResponse[]>(`/caja/turnos${query({ desde, hasta })}`),
  },
  /** Whether the web takes orders; only the staff changes it. */
  tienda: {
    estado: () => getPublic<TiendaOnline>("/tienda/estado"),
    cambiar: (abierta: boolean) => putAuth<TiendaOnline>("/tienda/estado", { abierta }),
  },
  /** Public settings of the customer alerts (push key, shop's WhatsApp). */
  avisos: {
    config: () => getPublic<AvisosConfig>("/avisos/config"),
  },
  /** Alerts of online orders for the back office. */
  notificaciones: {
    /** Online orders still waiting for somebody, oldest first. */
    pendientes: () => getAuth<AvisoPedido[]>("/notificaciones/pendientes"),
  },
  mostrador: {
    registrarVenta: (data: VentaMostradorRequest) => postAuth<PedidoResponse>("/mostrador/ventas", data),
    /** Counter sales of a day (yyyy-MM-dd, default today) with totals per payment method. */
    resumen: (fecha?: string, idTurno?: number) =>
      getAuth<ResumenCajaResponse>(`/mostrador/ventas/resumen${query({ fecha, idTurno })}`),
    /** Lines sold at the counter whose flavours were not registered yet (oldest first). */
    gustosPendientes: () => getAuth<GustoPendienteResponse[]>("/mostrador/gustos-pendientes"),
    /** Registers the flavours served for a line and discounts them from the buckets. */
    registrarGustos: (idDetalle: number, data: RegistroGustosRequest) =>
      postAuth<PedidoResponse>(`/mostrador/detalles/${idDetalle}/gustos`, data),
    /** Closes a line without registering flavours (reason required). */
    omitirGustos: (idDetalle: number, motivo: string) =>
      postAuthVoid(`/mostrador/detalles/${idDetalle}/omitir-gustos`, { motivo }),
  },
};

/** Why the alert stream stopped: the caller decides whether to reconnect. */
export type FinStream = "cerrado" | "no-autorizado" | "error";

/**
 * Reads an SSE stream until it closes or `signal` aborts. Uses fetch because EventSource cannot
 * send the Authorization header, and it runs outside the 15 s timeout of http(): the connection
 * stays open on purpose.
 */
async function leerStream(path: string, onEvento: (e: EventoSse) => void, signal: AbortSignal): Promise<FinStream> {
  const token = localStorage.getItem("token");
  if (!token) return "no-autorizado";
  let res: Response;
  try {
    res = await fetch(`${API}${path}`, {
      headers: { Authorization: `Bearer ${token}`, Accept: "text/event-stream" },
      cache: "no-store",
      signal,
    });
  } catch {
    return "error";
  }
  if (res.status === 401 || res.status === 403) return "no-autorizado";
  if (!res.ok || !res.body) return "error";

  const reader = res.body.pipeThrough(new TextDecoderStream()).getReader();
  const parser = crearParserSse(onEvento);
  try {
    for (;;) {
      const { value, done } = await reader.read();
      if (done) return "cerrado";
      parser(value);
    }
  } catch {
    return signal.aborted ? "cerrado" : "error";
  } finally {
    reader.cancel().catch(() => { /* already closed */ });
  }
}

/** Back-office alert stream (new orders, taken, closed). */
export function escucharAvisos(onEvento: (e: EventoSse) => void, signal: AbortSignal): Promise<FinStream> {
  return leerStream("/notificaciones/stream", onEvento, signal);
}

/** The customer's own orders, live (/orders): "pedido-estado" on every change. */
export function escucharMisPedidos(onEvento: (e: EventoSse) => void, signal: AbortSignal): Promise<FinStream> {
  return leerStream("/pedidos/stream", onEvento, signal);
}
