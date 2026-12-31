package com.seminario.heladeria.service;

import com.seminario.heladeria.config.ZonaHoraria;
import com.seminario.heladeria.dto.request.*;
import com.seminario.heladeria.dto.response.*;
import com.seminario.heladeria.entity.*;
import com.seminario.heladeria.repository.*;
import com.seminario.heladeria.exception.BusinessRuleException;
import com.seminario.heladeria.exception.ResourceNotFoundException;
import com.seminario.heladeria.notificacion.PedidoTomadoEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Slf4j
@Service
public class AdminService {

    private final ProductoRepository productoRepository;
    private final PedidoRepository pedidoRepository;
    private final HistorialEstadoRepository historialEstadoRepository;
    private final UsuarioRepository usuarioRepository;
    private final SaborRepository saborRepository;
    private final AdicionalRepository adicionalRepository;
    private final CategoriaRepository categoriaRepository;
    private final ZonaEnvioRepository zonaEnvioRepository;
    private final ClienteRepository clienteRepository;
    private final PedidoService pedidoService;
    private final StockService stockService;
    private final EstadoPedidoRegistro estadoPedidoRegistro;
    private final ApplicationEventPublisher eventPublisher;
    private final PagoService pagoService;
    private final TransferenciaService transferenciaService;
    private final CobroEntregaService cobroEntregaService;
    private final DiaDeCaja diaDeCaja;

    public AdminService(ProductoRepository productoRepository,
                        PedidoRepository pedidoRepository,
                        HistorialEstadoRepository historialEstadoRepository,
                        UsuarioRepository usuarioRepository,
                        ClienteRepository clienteRepository,
                        SaborRepository saborRepository,
                        AdicionalRepository adicionalRepository,
                        CategoriaRepository categoriaRepository,
                        ZonaEnvioRepository zonaEnvioRepository,
                        PedidoService pedidoService,
                        StockService stockService,
                        EstadoPedidoRegistro estadoPedidoRegistro,
                        ApplicationEventPublisher eventPublisher,
                        PagoService pagoService,
                        TransferenciaService transferenciaService,
                        CobroEntregaService cobroEntregaService,
                        DiaDeCaja diaDeCaja) {
        this.productoRepository = productoRepository;
        this.pedidoRepository = pedidoRepository;
        this.historialEstadoRepository = historialEstadoRepository;
        this.usuarioRepository = usuarioRepository;
        this.clienteRepository = clienteRepository;
        this.saborRepository = saborRepository;
        this.adicionalRepository = adicionalRepository;
        this.categoriaRepository = categoriaRepository;
        this.zonaEnvioRepository = zonaEnvioRepository;
        this.pedidoService = pedidoService;
        this.stockService = stockService;
        this.estadoPedidoRegistro = estadoPedidoRegistro;
        this.eventPublisher = eventPublisher;
        this.pagoService = pagoService;
        this.transferenciaService = transferenciaService;
        this.cobroEntregaService = cobroEntregaService;
        this.diaDeCaja = diaDeCaja;
    }

    @Transactional(readOnly = true)
    public DashboardStatsResponse getDashboardStats(CanalVenta canal) {
        String filtroCanal = CanalVenta.nombreOrNull(canal);
        DashboardStatsResponse stats = new DashboardStatsResponse();

        stats.setTotalProductos(productoRepository.count());
        stats.setTotalUsuarios(usuarioRepository.count());
        stats.setIngresosMes(pedidoRepository.sumIngresosDesde(
                diaDeCaja.inicio(diaDeCaja.actual().withDayOfMonth(1)), filtroCanal));

        // One pass over the history gives every count.
        List<DashboardStatsResponse.EstadoCount> pedidosPorEstado = new ArrayList<>();
        for (Object[] row : historialEstadoRepository.countPedidosByUltimoEstado(filtroCanal)) {
            pedidosPorEstado.add(new DashboardStatsResponse.EstadoCount(
                    (String) row[0],
                    ((Number) row[1]).longValue()
            ));
        }
        stats.setPedidosPorEstado(pedidosPorEstado);
        stats.setTotalPedidos(pedidosPorEstado.stream().mapToLong(DashboardStatsResponse.EstadoCount::getCantidad).sum());
        stats.setPedidosEntregados(contar(pedidosPorEstado, "ENTREGADO"));
        stats.setPedidosCancelados(contar(pedidosPorEstado, "CANCELADO") + contar(pedidosPorEstado, "RECHAZADO"));
        stats.setPedidosPendientes(contar(pedidosPorEstado, "PENDIENTE"));

        List<DashboardStatsResponse.ProductoVendido> productosMasVendidos = new ArrayList<>();
        for (Object[] row : pedidoRepository.findProductosMasVendidos(filtroCanal)) {
            productosMasVendidos.add(new DashboardStatsResponse.ProductoVendido(
                    (String) row[0],
                    ((Number) row[1]).longValue()
            ));
        }
        stats.setProductosMasVendidos(productosMasVendidos);

        stats.setSaboresBajoMinimo(saborRepository.findBajoMinimo().stream()
                .map(s -> new DashboardStatsResponse.SaborBajoMinimo(s.getIdSabor(), s.getNombre(),
                        s.getStockGramos(), s.getStockMinimoGramos(), s.getGramosPorBalde(), s.getDisponible()))
                .toList());

        return stats;
    }

    private static long contar(List<DashboardStatsResponse.EstadoCount> porEstado, String estado) {
        return porEstado.stream().filter(e -> estado.equals(e.getEstado()))
                .mapToLong(DashboardStatsResponse.EstadoCount::getCantidad).sum();
    }

    /** Orders of the current business day: after midnight, with the till open, the queue does not lose any. */
    @Transactional(readOnly = true)
    public List<PedidoResponse> listarPedidos(String estado, CanalVenta canal) {
        LocalDate hoy = diaDeCaja.actual();
        Instant desde = diaDeCaja.inicio(hoy);
        Instant hasta = diaDeCaja.inicio(hoy.plusDays(1));
        String filtro = estado == null || estado.isBlank() ? null : EstadoPedido.parse(estado).name();
        return pedidoService.buildResponses(
                pedidoRepository.findAdminPedidos(desde, hasta, filtro, CanalVenta.nombreOrNull(canal)));
    }

    @Transactional(readOnly = true)
    public PedidoResponse obtenerPedido(Long id) {
        Pedido pedido = pedidoService.findById(id);
        return pedidoService.buildResponse(pedido);
    }

    @Transactional
    public PedidoResponse cambiarEstadoPedido(Long id, CambioEstadoRequest request, Usuario operador) {
        Pedido pedido = pedidoService.findById(id);
        pagoService.bloquear(id);

        String estadoActual = historialEstadoRepository
                .findByPedidoIdPedidoOrderByFechaHoraAsc(id)
                .stream()
                .reduce((first, second) -> second)
                .map(HistorialEstado::getEstado)
                .orElse("PENDIENTE");
        EstadoPedido actual = EstadoPedido.parse(estadoActual);
        EstadoPedido nuevo = EstadoPedido.parse(request.getEstado());
        validarTransicion(pedido, actual, nuevo);

        if (nuevo == EstadoPedido.CANCELADO) {
            if (request.getMotivo() == null || request.getMotivo().isBlank()) {
                throw new BusinessRuleException("El motivo de cancelación es obligatorio");
            }
            pedidoService.cancelar(pedido, request.getMotivo().trim(), operador);
            return pedidoService.buildResponse(pedido);
        }

        if (nuevo == EstadoPedido.RECHAZADO) {
            // Same as a rejected Mercado Pago payment: the order will never be prepared.
            stockService.reponerPedido(pedido.getIdPedido(), operador);
            pagoService.cerrarPagoPendiente(id, "rechazado");
        }

        // Also a Mercado Pago order still unpaid (or rejected) whose customer ended up sending a transfer.
        String metodoPago = pedidoService.metodoPago(id);
        if (nuevo == EstadoPedido.PAGADO
                && (PagoService.TRANSFERENCIA.equals(metodoPago) || PagoService.MERCADO_PAGO.equals(metodoPago))) {
            transferenciaService.confirmar(pedido, operador);
            return pedidoService.buildResponse(pedido);
        }

        if (nuevo == EstadoPedido.ENTREGADO) {
            cobroEntregaService.cobrarSiEsEfectivo(pedido);
        }
        estadoPedidoRegistro.registrar(pedido, actual, nuevo, request.getMotivo(), operador);

        return pedidoService.buildResponse(pedido);
    }

    /**
     * A staff member takes an online order: the alert goes off on every screen and in Telegram.
     * It also moves to EN_PREPARACION (recorded with the operator): paid already, or in cash and charged on
     * delivery. Taking it twice is harmless for the same person; somebody else gets a clear error.
     */
    @Transactional
    public PedidoResponse tomarPedido(Long id, Usuario operador) {
        if (operador == null) {
            throw new BusinessRuleException("No se pudo identificar a quién toma el pedido");
        }
        Pedido pedido = pedidoService.findById(id);
        pagoService.bloquear(id); // a customer cancelling at the same moment waits
        if (pedido.getCanal() != CanalVenta.ONLINE) {
            throw new BusinessRuleException("Solo se toman los pedidos online");
        }
        if (pedido.getTomadoPor() != null) {
            if (pedido.getTomadoPor().getIdUsuario().equals(operador.getIdUsuario())) {
                return pedidoService.buildResponse(pedido);
            }
            throw new BusinessRuleException("Ya lo tomó " + nombreCorto(pedido.getTomadoPor().getEmail()));
        }
        EstadoPedido actual = EstadoPedido.parse(ultimoEstado(id));
        String metodoPago = pedidoService.metodoPago(id);
        if (actual == EstadoPedido.PENDIENTE && !PagoService.EFECTIVO.equals(metodoPago)) {
            throw new BusinessRuleException(PagoService.TRANSFERENCIA.equals(metodoPago)
                    ? "Primero confirmá que llegó la transferencia"
                    : "El pago con Mercado Pago todavía no se acreditó");
        }
        if (actual != EstadoPedido.PENDIENTE && actual != EstadoPedido.PAGADO) {
            throw new BusinessRuleException("El pedido ya está " + actual.name().toLowerCase().replace('_', ' '));
        }

        Instant ahora = Instant.now();
        if (pedidoRepository.tomar(id, operador.getIdUsuario(), ahora) == 0) {
            // Somebody else won the race between the check and the update.
            pedidoRepository.findById(id).map(Pedido::getTomadoPor).ifPresent(u -> {
                throw new BusinessRuleException("Ya lo tomó " + nombreCorto(u.getEmail()));
            });
            throw new BusinessRuleException("No se pudo tomar el pedido");
        }
        pedido.setTomadoPor(operador);
        pedido.setTomadoEn(ahora);

        validarTransicion(pedido, actual, EstadoPedido.EN_PREPARACION);
        estadoPedidoRegistro.registrar(pedido, actual, EstadoPedido.EN_PREPARACION,
                "Tomado por " + nombreCorto(operador.getEmail()), operador);
        eventPublisher.publishEvent(new PedidoTomadoEvent(id, operador.getIdUsuario(),
                nombreCorto(operador.getEmail()), ahora));
        log.info("Pedido {} tomado por {}", id, operador.getEmail());
        return pedidoService.buildResponse(pedido);
    }

    /** "cajero@rumba.com" -> "cajero": how people are called in the alerts (users have no name). */
    public static String nombreCorto(String email) {
        if (email == null) return "alguien";
        int arroba = email.indexOf('@');
        return arroba > 0 ? email.substring(0, arroba) : email;
    }

    private String ultimoEstado(Long idPedido) {
        return historialEstadoRepository.findByPedidoIdPedidoOrderByFechaHoraAsc(idPedido).stream()
                .reduce((first, second) -> second)
                .map(HistorialEstado::getEstado)
                .orElse(EstadoPedido.PENDIENTE.name());
    }

    private void validarTransicion(Pedido pedido, EstadoPedido actual, EstadoPedido nuevo) {
        // Cash is never "paid" before the delivery: the order goes straight to the kitchen.
        boolean efectivo = pagoService.esEfectivoSinCobrar(pedido.getIdPedido());
        boolean valida = switch (actual) {
            case PENDIENTE -> nuevo == (efectivo ? EstadoPedido.EN_PREPARACION : EstadoPedido.PAGADO)
                    || nuevo == EstadoPedido.RECHAZADO || nuevo == EstadoPedido.CANCELADO;
            case PAGADO -> nuevo == EstadoPedido.EN_PREPARACION;
            case EN_PREPARACION -> nuevo == EstadoPedido.CANCELADO
                    || (esRetiro(pedido) ? nuevo == EstadoPedido.LISTO_PARA_RETIRO
                    : esDelivery(pedido) && nuevo == EstadoPedido.EN_CAMINO);
            case EN_CAMINO -> nuevo == EstadoPedido.ENTREGADO || (efectivo && nuevo == EstadoPedido.CANCELADO);
            case LISTO_PARA_RETIRO -> nuevo == EstadoPedido.ENTREGADO;
            case RECHAZADO, ENTREGADO, CANCELADO -> false;
        };
        if (!valida) {
            throw new BusinessRuleException("Transición de estado no permitida: " + actual + " -> " + nuevo);
        }
    }

    private boolean esRetiro(Pedido pedido) {
        return "retiro".equalsIgnoreCase(pedido.getMetodoEntrega());
    }

    private boolean esDelivery(Pedido pedido) {
        return "delivery".equalsIgnoreCase(pedido.getMetodoEntrega());
    }

    @Transactional(readOnly = true)
    public List<IngresoMensualResponse> getIngresosMensuales(int meses, CanalVenta canal) {
        int clamped = Math.max(3, Math.min(12, meses));
        LocalDate to = diaDeCaja.actual();
        LocalDate from = to.minusMonths(clamped - 1).withDayOfMonth(1);
        Instant desde = from.atStartOfDay(ZonaHoraria.ARGENTINA).toInstant();
        Instant hasta = to.withDayOfMonth(1).atStartOfDay(ZonaHoraria.ARGENTINA).toInstant();

        List<Object[]> rows = pedidoRepository.sumIngresosPorMes(desde, hasta, CanalVenta.nombreOrNull(canal));
        List<IngresoMensualResponse> result = new ArrayList<>();
        for (Object[] row : rows) {
            result.add(new IngresoMensualResponse(
                    (String) row[0],
                    (BigDecimal) row[1],
                    ((Number) row[2]).longValue()
            ));
        }
        return result;
    }

    // --- SABORES ---

    @Transactional(readOnly = true)
    public List<SaborResponse> listarSabores() {
        return saborRepository.findAll().stream().map(SaborResponse::from).toList();
    }

    /** Un sabor nuevo nace sin stock: queda apagado por el sistema hasta que se cargue producción. */
    @Transactional
    public SaborResponse crearSabor(SaborRequest request) {
        Sabor sabor = new Sabor();
        sabor.setNombre(request.getNombre());
        sabor.setGramosPorBalde(request.getGramosPorBalde());
        sabor.setStockMinimoGramos(request.getStockMinimoGramos());
        aplicarApariencia(sabor, request);
        sabor.setStockGramos(0);
        sabor.setDisponible(false);
        sabor.setAgotadoAuto(Boolean.TRUE.equals(request.getDisponible()));
        return SaborResponse.from(saborRepository.save(sabor));
    }

    /**
     * Edita los datos del sabor, nunca su stock (eso es {@code StockSaborService}). Habilitar o
     * deshabilitar a mano limpia {@code agotadoAuto}: un sabor apagado a mano no se reactiva solo
     * al cargar producción.
     */
    @Transactional
    public SaborResponse actualizarSabor(Long id, SaborRequest request) {
        Sabor sabor = saborRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Sabor no encontrado"));
        sabor.setNombre(request.getNombre());
        sabor.setGramosPorBalde(request.getGramosPorBalde());
        sabor.setStockMinimoGramos(request.getStockMinimoGramos());
        aplicarApariencia(sabor, request);

        boolean disponible = Boolean.TRUE.equals(request.getDisponible());
        if (disponible != Boolean.TRUE.equals(sabor.getDisponible())) {
            if (disponible && sabor.getStockGramos() <= 0) {
                throw new BusinessRuleException("No se puede habilitar un sabor sin stock: cargá producción primero");
            }
            sabor.setDisponible(disponible);
            sabor.setAgotadoAuto(false);
        }
        return SaborResponse.from(saborRepository.save(sabor));
    }

    private static void aplicarApariencia(Sabor sabor, SaborRequest request) {
        String color = request.getColor();
        sabor.setColor(color == null ? null : color.toUpperCase(Locale.ROOT));
        sabor.setConChips(request.isConChips());
        sabor.setConVetas(request.isConVetas());
        sabor.setConFruta(request.isConFruta());
    }

    @Transactional
    public void eliminarSabor(Long id) {
        Sabor sabor = saborRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Sabor no encontrado"));
        sabor.setDisponible(false);
        sabor.setAgotadoAuto(false);
        saborRepository.save(sabor);
    }

    // --- ADICIONALES ---

    @Transactional(readOnly = true)
    public List<AdicionalResponse> listarAdicionales() {
        return adicionalRepository.findAll().stream().map(AdicionalResponse::from).toList();
    }

    @Transactional
    public AdicionalResponse crearAdicional(AdicionalRequest request) {
        Adicional adicional = new Adicional();
        adicional.setNombre(request.getNombre());
        adicional.setPrecioExtra(request.getPrecioExtra());
        adicional.setDisponible(request.getDisponible());
        return AdicionalResponse.from(adicionalRepository.save(adicional));
    }

    @Transactional
    public AdicionalResponse actualizarAdicional(Long id, AdicionalRequest request) {
        Adicional adicional = adicionalRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Adicional no encontrado"));
        adicional.setNombre(request.getNombre());
        adicional.setPrecioExtra(request.getPrecioExtra());
        adicional.setDisponible(request.getDisponible());
        return AdicionalResponse.from(adicionalRepository.save(adicional));
    }

    @Transactional
    public void eliminarAdicional(Long id) {
        Adicional adicional = adicionalRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Adicional no encontrado"));
        adicional.setDisponible(false);
        adicionalRepository.save(adicional);
    }

    // --- CATEGORIAS ---

    @Transactional(readOnly = true)
    public List<CategoriaResponse> listarCategorias() {
        return categoriaRepository.findAll().stream().map(CategoriaResponse::from).toList();
    }

    @Transactional
    public CategoriaResponse crearCategoria(CategoriaRequest request) {
        Categoria categoria = new Categoria();
        categoria.setNombre(request.getNombre());
        categoria.setRequiereSabores(request.getRequiereSabores());
        return CategoriaResponse.from(categoriaRepository.save(categoria));
    }

    @Transactional
    public CategoriaResponse actualizarCategoria(Long id, CategoriaRequest request) {
        Categoria categoria = categoriaRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Categoría no encontrada"));
        categoria.setNombre(request.getNombre());
        categoria.setRequiereSabores(request.getRequiereSabores());
        return CategoriaResponse.from(categoriaRepository.save(categoria));
    }

    @Transactional
    public void eliminarCategoria(Long id) {
        categoriaRepository.deleteById(id);
    }

    // --- ZONAS DE ENVIO ---

    @Transactional(readOnly = true)
    public List<ZonaEnvioResponse> listarZonas() {
        return zonaEnvioRepository.findAll().stream().map(ZonaEnvioResponse::from).toList();
    }

    @Transactional
    public ZonaEnvioResponse crearZona(ZonaRequest request) {
        ZonaEnvio zona = new ZonaEnvio();
        zona.setNombreZona(request.getNombreZona());
        zona.setCostoEnvio(request.getCostoEnvio());
        return ZonaEnvioResponse.from(zonaEnvioRepository.save(zona));
    }

    @Transactional
    public ZonaEnvioResponse actualizarZona(Long id, ZonaRequest request) {
        ZonaEnvio zona = zonaEnvioRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Zona no encontrada"));
        zona.setNombreZona(request.getNombreZona());
        zona.setCostoEnvio(request.getCostoEnvio());
        return ZonaEnvioResponse.from(zonaEnvioRepository.save(zona));
    }

    @Transactional
    public void eliminarZona(Long id) {
        zonaEnvioRepository.deleteById(id);
    }

    // --- USUARIOS ---

    @Transactional(readOnly = true)
    public List<UsuarioResponse> listarUsuarios() {
        List<Usuario> usuarios = usuarioRepository.findAll();
        java.util.Map<Long, Cliente> clientes = clienteRepository.findAll().stream()
                .collect(java.util.stream.Collectors.toMap(Cliente::getIdUsuario, c -> c));
        return usuarios.stream()
                .map(u -> clientes.containsKey(u.getIdUsuario())
                        ? UsuarioResponse.fromCliente(clientes.get(u.getIdUsuario())) : UsuarioResponse.from(u))
                .toList();
    }
}
