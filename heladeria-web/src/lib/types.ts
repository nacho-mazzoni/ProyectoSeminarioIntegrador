export interface UsuarioResponse {
  idUsuario: number
  email: string
  activo: boolean
  rol: string
  telefono?: string
  /** WhatsApp en formato E.164 ("+5493512345678"); null si no lo cargó. */
  telefonoWhatsapp?: string | null
  /** Avisos del pedido por email (vienen activados). */
  aceptaAvisosEmail?: boolean
  /** Consentimiento para WhatsApp automático. */
  aceptaWhatsapp?: boolean
}

export interface CrearUsuarioRequest {
  email: string
  password: string
  telefono?: string
  idRol: number
}

export interface AuthResponse {
  token: string
  usuario: UsuarioResponse
}

export interface CategoriaResponse {
  idCategoria: number
  nombre: string
  requiereSabores: boolean
}

export interface ProductoResponse {
  idProducto: number
  nombre: string
  stockEnvases: number
  precioBase: number
  maxSabores: number
  maxBochas?: number
  precioPorBocha?: number
  /** Potes: gramos de helado por unidad, repartidos entre los sabores elegidos. */
  gramosPorUnidad?: number
  /** Cucuruchos y vasitos: gramos que descuenta cada bocha. */
  gramosPorBocha?: number
  activo: boolean
  categoria: CategoriaResponse
  sabores?: SaborResponse[]
}

/** How a flavor looks in the store. Without a color, the name decides (lib/sabor-color.ts). */
export interface AparienciaSabor {
  /** #RRGGBB */
  color: string | null
  conChips: boolean
  conVetas: boolean
  conFruta: boolean
}

export interface SaborResponse extends AparienciaSabor {
  idSabor: number
  nombre: string
  stockGramos: number
  gramosPorBalde: number
  stockMinimoGramos: number
  /** stockGramos / gramosPorBalde, con 2 decimales. */
  stockBaldes: number
  bajoMinimo: boolean
  disponible: boolean
  /** true si el sistema lo apagó por quedarse sin stock (la producción lo reactiva). */
  agotadoAuto: boolean
}

export type TipoMovimiento = "PRODUCCION" | "VENTA" | "CANCELACION" | "AJUSTE" | "MERMA"

export interface MovimientoStockResponse {
  idMovimiento: number
  tipo: TipoMovimiento
  /** Con signo: positivo entra stock, negativo sale. */
  gramos: number
  idPedido?: number | null
  usuario?: string | null
  motivo?: string | null
  fecha: string
}

export interface PaginaResponse<T> {
  contenido: T[]
  pagina: number
  tamanio: number
  total: number
  totalPaginas: number
}

export interface AdicionalResponse {
  idAdicional: number
  nombre: string
  precioExtra: number
  disponible: boolean
}

export interface ZonaEnvioResponse {
  idZona: number
  nombreZona: string
  costoEnvio: number
}

export interface DireccionResponse {
  idDireccion: number
  calle: string
  numero: string
  ciudad: string
  referencia?: string
  zona: string
  idZona: number
}

export type GustosEstado = "NO_APLICA" | "PENDIENTE" | "REGISTRADO" | "OMITIDO"

export interface DetallePedidoResponse {
  idDetalle: number
  cantidad: number
  precioUnitHist: number
  producto: string
  /** Bochas de un cucurucho/vasito (null en el resto de los productos). */
  cantidadBochas?: number | null
  /** Gustos máximos por unidad (potes): "hasta N gustos" en el ticket. */
  maxSabores?: number | null
  /** Mostrador: si los gustos de la línea ya se cargaron. */
  gustosEstado?: GustosEstado
  sabores: string[]
  adicionales: string[]
}

export interface HistorialResponse {
  idHist: number
  fechaHora: string
  estado: string
  notas?: string
}

/** Sales channel: online shop or counter (mostrador). */
export type CanalVenta = "ONLINE" | "MOSTRADOR"

/** Counter payment methods (Mercado Pago is online only). */
export type MetodoPagoMostrador = "efectivo" | "debito" | "credito" | "transferencia"

/**
 * Facturación de un pedido: PENDIENTE (nadie decidió), SOLICITADA (se eligió facturar, falta emitirla
 * en ARCA), EMITIDA (tiene CAE) o SIN_FACTURA (se eligió no facturar; se puede facturar después).
 */
export type FacturacionEstado = "PENDIENTE" | "SOLICITADA" | "EMITIDA" | "SIN_FACTURA"

export type CondicionIva = "CONSUMIDOR_FINAL" | "RESPONSABLE_INSCRIPTO" | "MONOTRIBUTO" | "EXENTO"

/** A quién va la factura. Vacío = consumidor final sin identificar. */
export interface ReceptorRequest {
  condicionIva?: CondicionIva
  docTipo?: "CUIT" | "DNI"
  docNumero?: string
  nombre?: string
}

export type ComprobanteEstado = "PENDIENTE" | "ENVIANDO" | "AUTORIZADO" | "RECHAZADO" | "ANULADO"

/** Comprobante electrónico de ARCA (factura o nota de crédito), con todo lo necesario para imprimirlo. */
export interface ComprobanteResponse {
  idComprobante: number
  idPedido: number
  tipo: "FACTURA_A" | "FACTURA_B" | "NOTA_CREDITO_A" | "NOTA_CREDITO_B"
  letra: "A" | "B"
  /** "Factura B", "Nota de crédito A" */
  etiqueta: string
  codigo: number
  puntoVenta: number
  numero: number | null
  /** "0003-00000042" */
  numeroFormateado: string
  fecha: string | null
  total: number
  neto: number
  iva: number
  docTipo: number
  docNro: number
  condicionIvaReceptor: string
  receptorNombre: string | null
  cae: string | null
  caeVencimiento: string | null
  estado: ComprobanteEstado
  intentos: number
  proximoIntento: string
  ultimoError: string | null
  observaciones: string | null
  /** Nota de crédito: la factura que anula ("Factura B 0003-00000042"). */
  asociado: string | null
  ambiente: "HOMOLOGACION" | "PRODUCCION"
  qrUrl: string | null
  creado: string
  emisor: {
    razonSocial: string
    cuit: number
    domicilio: string
    condicionIva: string
    ingresosBrutos: string
    inicioActividades: string
  }
}

/** `desde` is null until it opens for the first time. */
export interface TiendaOnline {
  abierta: boolean
  desde: string | null
}

/** A staff member's work period. `minutos` counts an open one until now. */
export interface JornadaResponse {
  idJornada: number
  idUsuario: number
  usuario: string
  rol: string | null
  entrada: string
  salida: string | null
  abierta: boolean
  minutos: number
  /** Longer than 14 h (or open that long): someone probably forgot to clock out. */
  aRevisar: boolean
  manual: boolean
  editadaPor: string | null
  editadaEn: string | null
  motivoEdicion: string | null
  entradaOriginal: string | null
  salidaOriginal: string | null
}

export interface JornadaRequest {
  idUsuario?: number
  entrada: string
  salida?: string | null
  motivo: string
}

export interface FacturacionEstadoResponse {
  configurado: boolean
  faltante: string | null
  ambiente: "HOMOLOGACION" | "PRODUCCION"
  puntoVenta: number
  porResolver: number
}

export interface PedidoResponse {
  idPedido: number
  numeroSeguimiento?: string
  fecha: string
  metodoEntrega: string
  metodoPago?: string
  estadoPago?: string
  /** Mercado Pago checkout link. */
  initPoint?: string | null
  total: number
  canal?: CanalVenta
  /** Customer e-mail; null for counter sales to walk-in customers. */
  cliente: string | null
  /** Staff member who charged a counter sale. */
  vendedor?: string | null
  montoRecibido?: number | null
  vuelto?: number | null
  /** The customer said the transfer was sent and nobody checked it yet. */
  transferenciaAvisadaEn?: string | null
  /** The shop looked for the transfer and it was not in the account yet. */
  transferenciaNoVistaEn?: string | null
  /** Online: e-mail of the staff member who took the order (null until somebody does). */
  tomadoPor?: string | null
  tomadoEn?: string | null
  /** Cuándo se aceptó: lo primero entre "lo tomaron" y "pasó a en preparación". */
  aceptadoEn?: string | null
  /** Si lleva factura (lo decide el staff); null en pedidos anteriores a la facturación. Solo staff. */
  facturacion?: FacturacionEstado | null
  /** Quién decidió la facturación y cuándo. */
  facturacionPor?: string | null
  facturacionEn?: string | null
  direccion: string
  promocion?: string
  detalles: DetallePedidoResponse[]
  historial: HistorialResponse[]
}

/** Online order waiting for somebody (banner of the back office and Telegram message). */
export interface AvisoPedido {
  idPedido: number
  numeroSeguimiento?: string | null
  fecha: string
  metodoEntrega: string
  zona?: string | null
  direccion?: string | null
  cliente?: string | null
  cantidadItems: number
  /** "2 × Pote 1/2 Kg (Chocolate, Vainilla) + Cremora" */
  items: string[]
  total: number
  metodoPago?: string | null
  estadoPago?: string | null
  estado: string
  canal: CanalVenta
  tomadoPor?: string | null
  pendiente: boolean
  /** Set = it waits for somebody to check the transfer, not to be taken. */
  transferenciaAvisadaEn?: string | null
}

/** Una línea es de un producto o de un adicional (con su propia cantidad), nunca de los dos. */
export interface CartItem {
  id: string
  product: ProductoResponse | null
  adicional?: AdicionalResponse
  quantity: number
  sabores: SaborResponse[]
  unitPrice: number
  /** Mostrador: bochas de un cucurucho/vasito (los gustos se cargan después de la venta). */
  bochas?: number
}

// --- Tipos legacy (páginas admin y perfil) ---

export interface Usuario {
  idUsuario: number
  email: string
  activo: boolean
  rol: string
  telefono?: string
}

export interface Rol {
  idRol: number
  nombreRol: string
}

export interface Categoria {
  idCategoria: number
  nombre: string
  requiereSabores: boolean
}

export interface Producto {
  idProducto: number
  nombre: string
  stockEnvases: number
  precioBase: number
  maxSabores: number
  gramosPorUnidad?: number
  gramosPorBocha?: number
  activo: boolean
  categoria: Categoria
  sabores?: Sabor[]
}

export interface Sabor extends AparienciaSabor {
  idSabor: number
  nombre: string
  stockGramos: number
  gramosPorBalde: number
  stockMinimoGramos: number
  stockBaldes: number
  bajoMinimo: boolean
  disponible: boolean
  agotadoAuto: boolean
}

export interface Adicional {
  idAdicional: number
  nombre: string
  precioExtra: number
  disponible: boolean
}

export interface ZonaEnvio {
  idZona: number
  nombreZona: string
  costoEnvio: number
}

export interface Direccion {
  idDireccion: number
  calle: string
  numero: string
  ciudad: string
  referencia?: string
  zona: string
  idZona: number
}

export interface DetallePedido {
  idDetalle: number
  cantidad: number
  precioUnitHist: number
  producto: string
  cantidadBochas?: number | null
  maxSabores?: number | null
  gustosEstado?: GustosEstado
  sabores: string[]
  adicionales: string[]
}

export interface HistorialEstado {
  idHist: number
  fechaHora: string
  estado: string
  notas?: string
}

export interface Pedido {
  idPedido: number
  numeroSeguimiento?: string
  fecha: string
  metodoEntrega: string
  total: number
  canal?: CanalVenta
  cliente: string | null
  vendedor?: string | null
  direccion: string
  promocion?: string
  metodoPago?: string
  estadoPago?: string
  detalles: DetallePedido[]
  historial: HistorialEstado[]
}

// --- Admin types ---

export interface DashboardStatsResponse {
  totalProductos: number
  /** Every order placed; the ones neither delivered nor cancelled are in progress. */
  totalPedidos: number
  pedidosEntregados: number
  pedidosCancelados: number
  pedidosPendientes: number
  totalUsuarios: number
  ingresosMes: number
  pedidosPorEstado: { estado: string; cantidad: number }[]
  productosMasVendidos: { producto: string; cantidad: number }[]
  /** Sabores bajo su stock mínimo (no depende del filtro por canal). */
  saboresBajoMinimo: SaborBajoMinimo[]
}

export interface SaborBajoMinimo {
  idSabor: number
  nombre: string
  stockGramos: number
  stockMinimoGramos: number
  gramosPorBalde: number
  disponible: boolean
}

export interface IngresoMensual {
  mes: string
  total: number
  cantidad: number
}

export interface ProductoRequest {
  nombre: string
  /** Required to create. When editing, leave it out unless the person changed it: sales keep moving it. */
  stockEnvases?: number
  /** With `stockEnvases` when editing: the stock on screen. If it changed since, the server saves nothing. */
  stockEnvasesAnterior?: number
  precioBase: number
  maxSabores: number
  idCategoria: number
  maxBochas?: number
  precioPorBocha?: number
  gramosPorUnidad?: number
  gramosPorBocha?: number
}

/** Datos del sabor. El stock NO se edita acá: cambia con producción, ajustes, mermas y ventas. */
export interface SaborRequest extends AparienciaSabor {
  nombre: string
  gramosPorBalde: number
  stockMinimoGramos: number
  disponible: boolean
}

export interface ProduccionRequest {
  baldes: number
  motivo?: string
}

export interface AjusteStockRequest {
  tipo: "AJUSTE" | "MERMA"
  /** AJUSTE: con signo (positivo suma, negativo resta). MERMA: cantidad perdida, positiva. */
  gramos: number
  motivo: string
}

export interface AdicionalRequest {
  nombre: string
  precioExtra: number
  disponible: boolean
}

export interface CategoriaRequest {
  nombre: string
  requiereSabores: boolean
}

export interface ZonaRequest {
  nombreZona: string
  costoEnvio: number
}

export interface CambioEstadoRequest {
  estado: string
  motivo?: string
}

// --- Otros tipos ---

export interface CarritoItem {
  idItem: number
  idProducto: number
  nombre: string
  cantidad: number
  precioBase: number
  sabores: string[]
  adicionales: string[]
}

export interface Carrito {
  idCarrito: number
  items: CarritoItem[]
  subtotal: number
}

export interface CheckoutResponse {
  idPedido: number
  numeroSeguimiento?: string
  fecha: string
  metodoEntrega: string
  metodoPago?: string
  estadoPago?: string
  total: number
  cliente: string
  direccion: string
  promocion?: string
  detalles: DetallePedidoResponse[]
  historial: HistorialResponse[]
  initPoint?: string
}

export interface ReporteRankingItem {
  nombre: string
  cantidadVendida: number
}

export interface Promocion {
  idPromocion: number
  codigo: string
  descripcion?: string
  porcDesc: number
  activa: boolean
  createdAt: string
  fechaInicio?: string
  fechaFin?: string
}

export interface RolResponse {
  idRol: number
  nombreRol: string
}

export interface ReporteDashboardResponse {
  totalUsuarios: number
  totalProductos: number
  /** Every order placed; the ones neither delivered nor cancelled are in progress. */
  totalPedidos: number
  pedidosEntregados: number
  pedidosCancelados: number
  ingresosTotales: number
  topProductos: ReporteRankingItem[]
  topSabores: ReporteRankingItem[]
}

export interface ReporteIngresosResponse {
  /** First opening of the till in the period; null if it never opened. */
  apertura: string | null
  /** Last close; null while the till is open. */
  cierre: string | null
  /** Income of the delivered orders, by delivery date. */
  totalIngresos: number
  cantidadVentas: number
  promedio: number
  /** Every order placed in the period (a rejected payment counts as cancelled). */
  cantidadPedidos: number
  pedidosEntregados: number
  pedidosCancelados: number
  porDia: { fecha: string; total: number; cantidad: number; entregados: number; cancelados: number }[]
}

export interface DashboardResponse {
  totalUsuarios: number
  totalProductos: number
  /** Every order placed; the ones neither delivered nor cancelled are in progress. */
  totalPedidos: number
  pedidosEntregados: number
  pedidosCancelados: number
  ingresosTotales: number
  topProductos: { nombre: string; cantidadVendida: number }[]
}

export interface ReportePedidosResponse {
  pedidos: Pedido[]
  totalPages: number
  totalElements: number
}

export interface VentaMostradorRequest {
  metodoPago: MetodoPagoMostrador
  montoRecibido?: number
  /** El cajero siempre elige: true = factura, false = sin factura. */
  facturar: boolean
  /** A quién se factura; vacío = consumidor final. */
  receptor?: ReceptorRequest
  detalles: {
    idProducto?: number
    idAdicional?: number
    cantidad: number
    idsSabor?: number[]
    /** Mostrador: bochas de un cucurucho/vasito; la venta no lleva gustos. */
    cantidadBochas?: number
  }[]
}

/** Línea de una venta de mostrador cuyos gustos falta cargar. */
export interface GustoPendienteResponse {
  idDetalle: number
  idPedido: number
  numeroSeguimiento: string
  fecha: string
  idProducto: number
  producto: string
  cantidad: number
  /** BOCHA: bochas por gusto (cucurucho/vasito). PESO: partes del pote. */
  tipoConsumo: "BOCHA" | "PESO"
  /** Bochas a repartir en total (solo BOCHA). */
  bochasTotales?: number | null
  /** Máximo de gustos (solo PESO). */
  maxGustos?: number | null
  /** Vacío = cualquier sabor. */
  idsSaborPermitidos: number[]
}

export interface RegistroGustosRequest {
  gustos: { idSabor: number; bochas: number }[]
}

export interface RetiroCajaResponse {
  idRetiro: number
  monto: number
  motivo: string
  usuario: string
  fecha: string
}

/** Turno de caja; mientras está abierto, efectivoEsperado es el cálculo en vivo. */
export interface TurnoCajaResponse {
  idTurno: number
  abierto: boolean
  abiertoPor: string
  fechaApertura: string
  fondoInicial: number
  cerradoPor: string | null
  fechaCierre: string | null
  cantidadVentas: number
  totalVentas: number
  ventasEfectivo: number
  ventasDebito: number
  ventasCredito: number
  ventasTransferencia: number
  totalRetiros: number
  retiros: RetiroCajaResponse[]
  efectivoEsperado: number
  efectivoContado: number | null
  diferencia: number | null
  notas: string | null
  gustosPendientes: number
}

export interface ResumenCajaResponse {
  fecha: string
  cantidadVentas: number
  total: number
  porMedio: { metodoPago: string; cantidad: number; total: number }[]
  ventas: PedidoResponse[]
}

export interface UsuarioRequest {
  email: string
  password?: string
  idRol: number
}

/** Aviso al cliente que pide el panel: ACEPTADO, LISTO, EN_CAMINO o CANCELADO. */
export type TipoAvisoCliente = "ACEPTADO" | "LISTO" | "EN_CAMINO" | "CANCELADO" | "TRANSF_NO_VISTA"

/** Cómo llegarle al cliente de un pedido y qué avisos ya salieron (panel del pedido). */
export interface AvisosClienteResponse {
  telefonoWhatsapp: string | null
  aceptaAvisosEmail: boolean
  aceptaWhatsapp: boolean
  avisos: {
    canal: "EMAIL" | "PUSH" | "WHATSAPP" | "WHATSAPP_MANUAL"
    tipo: TipoAvisoCliente
    estado: "PENDIENTE" | "ENVIADO" | "FALLIDO" | "OMITIDO"
    fecha: string
    /** Email de quien lo mandó (solo los manuales). */
    operador: string | null
  }[]
}

/** Cuenta del local para pagar un pedido web por transferencia (viene al menos el alias o el CBU). */
export interface DatosTransferencia {
  alias: string | null
  cbu: string | null
  titular: string | null
  /** Donde el cliente manda el comprobante (E.164). */
  whatsapp: string
}

/** Configuración pública de los avisos al cliente. */
export interface AvisosConfig {
  /** Clave VAPID para suscribirse a las notificaciones; null = push apagado. */
  pushClavePublica: string | null
  /** WhatsApp del local (E.164) para "Seguí tu pedido por WhatsApp"; null = sin botón. */
  whatsappLocal: string | null
  /** WhatsApp automático (Cloud API) encendido: solo entonces se pide el consentimiento. */
  whatsappAutomatico: boolean
}
