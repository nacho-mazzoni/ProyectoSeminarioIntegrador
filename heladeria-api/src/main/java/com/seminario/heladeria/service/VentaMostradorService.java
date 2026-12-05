package com.seminario.heladeria.service;

import com.seminario.heladeria.dto.request.VentaMostradorRequest;
import com.seminario.heladeria.dto.response.PedidoResponse;
import com.seminario.heladeria.dto.response.ResumenCajaResponse;
import com.seminario.heladeria.entity.*;
import com.seminario.heladeria.exception.BusinessRuleException;
import com.seminario.heladeria.repository.HistorialEstadoRepository;
import com.seminario.heladeria.repository.PedidoRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

/**
 * Sales made at the counter (mostrador). They reuse the order rules of {@link ArmadoPedido}
 * (lines, prices, stock) and are born ENTREGADO with an approved payment: the customer
 * pays and takes the ice cream on the spot.
 */
@Slf4j
@Service
public class VentaMostradorService {

    private final PedidoRepository pedidoRepository;
    private final HistorialEstadoRepository historialEstadoRepository;
    private final ArmadoPedido armadoPedido;
    private final PagoService pagoService;
    private final PedidoService pedidoService;
    private final TurnoCajaService turnoCajaService;

    public VentaMostradorService(PedidoRepository pedidoRepository,
                                 HistorialEstadoRepository historialEstadoRepository,
                                 ArmadoPedido armadoPedido,
                                 PagoService pagoService,
                                 PedidoService pedidoService,
                                 TurnoCajaService turnoCajaService) {
        this.pedidoRepository = pedidoRepository;
        this.historialEstadoRepository = historialEstadoRepository;
        this.armadoPedido = armadoPedido;
        this.pagoService = pagoService;
        this.pedidoService = pedidoService;
        this.turnoCajaService = turnoCajaService;
    }

    /**
     * Registers a counter sale in one transaction: order, lines, stock, ENTREGADO state and
     * approved payment. Any failure (stock, cash not enough, ...) rolls everything back.
     */
    @Transactional
    public Pedido registrarVenta(VentaMostradorRequest request, Usuario vendedor) {
        if (vendedor == null) {
            throw new BusinessRuleException("No se pudo identificar al vendedor");
        }
        String metodoPago = request.getMetodoPago() == null
                ? "" : request.getMetodoPago().trim().toLowerCase(Locale.ROOT);
        if (!PagoService.METODOS_MOSTRADOR.contains(metodoPago)) {
            throw new BusinessRuleException("Medio de pago inválido para el mostrador");
        }
        if (PagoService.EFECTIVO.equals(metodoPago) && request.getMontoRecibido() == null) {
            throw new BusinessRuleException("Ingresá el monto recibido en efectivo");
        }
        if (request.getDetalles() == null || request.getDetalles().isEmpty()) {
            throw new BusinessRuleException("La venta debe tener al menos un producto");
        }

        // The sale belongs to the open cash shift (locked while it is written); no shift, no sale.
        TurnoCaja turno = turnoCajaService.turnoAbiertoParaVenta();

        Instant ahora = Instant.now();
        Pedido pedido = new Pedido();
        pedido.setFecha(ahora);
        pedido.setNumeroSeguimiento(ArmadoPedido.generarNumeroSeguimiento());
        pedido.setCanal(CanalVenta.MOSTRADOR);
        pedido.setMetodoEntrega(PedidoService.ENTREGA_RETIRO);
        pedido.setVendedor(vendedor);
        pedido.setTurno(turno);
        pedido.setTotal(BigDecimal.ZERO);
        pedido = pedidoRepository.save(pedido);

        BigDecimal subtotal = armadoPedido.armarDetalles(pedido, request.getDetalles());
        pedido.setTotal(ArmadoPedido.calcularTotal(subtotal, null, PedidoService.ENTREGA_RETIRO, null));
        pedido = pedidoRepository.save(pedido);

        HistorialEstado historial = new HistorialEstado();
        historial.setFechaHora(ahora);
        historial.setEstado(EstadoPedido.ENTREGADO.name());
        historial.setNotas("Venta en mostrador");
        historial.setPedido(pedido);
        historial.setOperador(vendedor);
        historialEstadoRepository.save(historial);

        pagoService.registrarPagoMostrador(pedido, metodoPago, request.getMontoRecibido());

        log.info("Venta en mostrador {} registrada por {}: total {} ({})",
                pedido.getNumeroSeguimiento(), vendedor.getEmail(), pedido.getTotal(), metodoPago);
        return pedido;
    }

    /** Counter sales of the given day (server time zone), newest first, with totals per method. */
    @Transactional(readOnly = true)
    public ResumenCajaResponse resumenDelDia(LocalDate fecha) {
        return resumenDelDia(fecha, null);
    }

    /** Same, optionally limited to one cash shift ({@code idTurno} wins over the date). */
    @Transactional(readOnly = true)
    public ResumenCajaResponse resumenDelDia(LocalDate fecha, Long idTurno) {
        LocalDate dia = fecha != null ? fecha : LocalDate.now();
        ZoneId zona = ZoneId.systemDefault();
        Instant desde = dia.atStartOfDay(zona).toInstant();
        Instant hasta = dia.plusDays(1).atStartOfDay(zona).toInstant();

        List<Pedido> pedidos = idTurno != null
                ? pedidoRepository.findByTurnoIdTurnoOrderByFechaDesc(idTurno)
                : pedidoRepository.findByCanalAndFechaGreaterThanEqualAndFechaLessThanOrderByFechaDesc(CanalVenta.MOSTRADOR, desde, hasta);
        List<PedidoResponse> ventas = pedidos.stream().map(pedidoService::buildResponse).toList();

        Map<String, long[]> cantidades = new LinkedHashMap<>();
        Map<String, BigDecimal> totales = new LinkedHashMap<>();
        for (String metodo : List.of(PagoService.EFECTIVO, PagoService.DEBITO, PagoService.CREDITO, PagoService.TRANSFERENCIA)) {
            cantidades.put(metodo, new long[1]);
            totales.put(metodo, BigDecimal.ZERO);
        }
        BigDecimal total = BigDecimal.ZERO;
        for (PedidoResponse venta : ventas) {
            String metodo = venta.getMetodoPago() != null ? venta.getMetodoPago() : "sin_pago";
            cantidades.computeIfAbsent(metodo, k -> new long[1])[0]++;
            totales.merge(metodo, venta.getTotal(), BigDecimal::add);
            total = total.add(venta.getTotal());
        }

        List<ResumenCajaResponse.TotalPorMedio> porMedio = new ArrayList<>();
        cantidades.forEach((metodo, cantidad) ->
                porMedio.add(new ResumenCajaResponse.TotalPorMedio(metodo, cantidad[0], totales.get(metodo))));

        return new ResumenCajaResponse(dia, ventas.size(), total, porMedio, ventas);
    }
}
