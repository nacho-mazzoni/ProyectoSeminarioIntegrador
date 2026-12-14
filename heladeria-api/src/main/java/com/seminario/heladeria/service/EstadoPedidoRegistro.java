package com.seminario.heladeria.service;

import com.seminario.heladeria.entity.EstadoPedido;
import com.seminario.heladeria.entity.HistorialEstado;
import com.seminario.heladeria.entity.Pedido;
import com.seminario.heladeria.entity.Usuario;
import com.seminario.heladeria.notificacion.PedidoEstadoCambiadoEvent;
import com.seminario.heladeria.repository.HistorialEstadoRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * The only place that writes an order state: saves the {@link HistorialEstado} row and publishes
 * {@link PedidoEstadoCambiadoEvent} (alerts, live screens and, later, WhatsApp listen to it).
 */
@Component
public class EstadoPedidoRegistro {

    private final HistorialEstadoRepository historialEstadoRepository;
    private final ApplicationEventPublisher publisher;

    public EstadoPedidoRegistro(HistorialEstadoRepository historialEstadoRepository,
                                ApplicationEventPublisher publisher) {
        this.historialEstadoRepository = historialEstadoRepository;
        this.publisher = publisher;
    }

    public HistorialEstado registrar(Pedido pedido, EstadoPedido anterior, EstadoPedido nuevo,
                                     String notas, Usuario operador) {
        return registrar(pedido, anterior, nuevo, notas, operador, Instant.now());
    }

    public HistorialEstado registrar(Pedido pedido, EstadoPedido anterior, EstadoPedido nuevo,
                                     String notas, Usuario operador, Instant fecha) {
        HistorialEstado historial = new HistorialEstado();
        historial.setFechaHora(fecha);
        historial.setEstado(nuevo.name());
        historial.setNotas(notas);
        historial.setPedido(pedido);
        historial.setOperador(operador);
        historialEstadoRepository.save(historial);

        publisher.publishEvent(new PedidoEstadoCambiadoEvent(
                pedido.getIdPedido(), pedido.getCanal(), anterior, nuevo,
                operador == null ? null : operador.getIdUsuario(),
                operador == null ? null : operador.getEmail(),
                fecha));
        return historial;
    }
}
