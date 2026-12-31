package com.seminario.heladeria.service;

import com.seminario.heladeria.dto.request.VentaMostradorRequest;
import com.seminario.heladeria.dto.response.PedidoResponse;
import com.seminario.heladeria.dto.response.ResumenCajaResponse;
import com.seminario.heladeria.entity.*;
import com.seminario.heladeria.exception.BusinessRuleException;
import com.seminario.heladeria.facturacion.FacturacionService;
import com.seminario.heladeria.facturacion.ReceptorFactura;
import com.seminario.heladeria.repository.PedidoRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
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
    private final EstadoPedidoRegistro estadoPedidoRegistro;
    private final ArmadoPedido armadoPedido;
    private final PagoService pagoService;
    private final PedidoService pedidoService;
    private final TurnoCajaService turnoCajaService;
    private final FacturacionService facturacionService;
    private final DiaDeCaja diaDeCaja;

    public VentaMostradorService(PedidoRepository pedidoRepository,
                                 EstadoPedidoRegistro estadoPedidoRegistro,
                                 ArmadoPedido armadoPedido,
                                 PagoService pagoService,
                                 PedidoService pedidoService,
                                 TurnoCajaService turnoCajaService,
                                 FacturacionService facturacionService,
                                 DiaDeCaja diaDeCaja) {
        this.pedidoRepository = pedidoRepository;
        this.estadoPedidoRegistro = estadoPedidoRegistro;
        this.armadoPedido = armadoPedido;
        this.pagoService = pagoService;
        this.pedidoService = pedidoService;
        this.turnoCajaService = turnoCajaService;
        this.facturacionService = facturacionService;
        this.diaDeCaja = diaDeCaja;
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
        if (request.getFacturar() == null) {
            throw new BusinessRuleException("Elegí si la venta se factura o no");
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
        // The cashier chose while charging: invoice (issued with ARCA) or no invoice.
        pedido.decidirFacturacion(Boolean.TRUE.equals(request.getFacturar())
                ? FacturacionEstado.SOLICITADA : FacturacionEstado.SIN_FACTURA, vendedor, ahora);
        pedido.setTotal(BigDecimal.ZERO);
        pedido = pedidoRepository.save(pedido);

        BigDecimal subtotal = armadoPedido.armarDetalles(pedido, request.getDetalles());
        pedido.setTotal(ArmadoPedido.calcularTotal(subtotal, null, PedidoService.ENTREGA_RETIRO, null));
        pedido = pedidoRepository.save(pedido);
        // Validated before charging: a wrong CUIT never leaves a sale half registered.
        ReceptorFactura receptor = Boolean.TRUE.equals(request.getFacturar())
                ? facturacionService.receptor(request.getReceptor(), pedido.getTotal()) : null;

        estadoPedidoRegistro.registrar(pedido, null, EstadoPedido.ENTREGADO, "Venta en mostrador", vendedor, ahora);

        pagoService.registrarPagoMostrador(pedido, metodoPago, request.getMontoRecibido());
        if (receptor != null) {
            // Issued with ARCA after the commit; printing it is up to the cashier.
            facturacionService.solicitarFactura(pedido, receptor, vendedor);
        }

        log.info("Venta en mostrador {} registrada por {}: total {} ({}, facturación {})",
                pedido.getNumeroSeguimiento(), vendedor.getEmail(), pedido.getTotal(), metodoPago,
                pedido.getFacturacion());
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
        LocalDate dia = fecha != null ? fecha : diaDeCaja.actual();
        Instant desde = diaDeCaja.inicio(dia);
        Instant hasta = diaDeCaja.inicio(dia.plusDays(1));

        List<Pedido> pedidos = idTurno != null
                ? pedidoRepository.findByTurnoIdTurnoOrderByFechaDesc(idTurno)
                : pedidoRepository.findByCanalAndFechaGreaterThanEqualAndFechaLessThanOrderByFechaDesc(CanalVenta.MOSTRADOR, desde, hasta);
        List<PedidoResponse> ventas = pedidoService.buildResponses(pedidos);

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
