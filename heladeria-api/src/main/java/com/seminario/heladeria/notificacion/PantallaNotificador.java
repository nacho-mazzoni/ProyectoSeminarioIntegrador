package com.seminario.heladeria.notificacion;

import com.seminario.heladeria.dto.response.AvisoPedidoResponse;
import com.seminario.heladeria.entity.CanalNotificacion;
import com.seminario.heladeria.entity.NotificacionEnviada;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/** Back-office screens (cashier, admin): pushes the alert through {@link SseHub}. Always on. */
@Component
@Order(1)
public class PantallaNotificador implements CanalAviso {

    public static final String EVENTO_NUEVO = "pedido-nuevo";
    public static final String EVENTO_CERRADO = "aviso-cerrado";
    public static final String EVENTO_TRANSFERENCIA = "transferencia-avisada";

    private final SseHub hub;

    public PantallaNotificador(SseHub hub) {
        this.hub = hub;
    }

    @Override
    public CanalNotificacion canal() {
        return CanalNotificacion.PANTALLA;
    }

    @Override
    public boolean activo() {
        return true;
    }

    @Override
    public String pedidoNuevo(AvisoPedidoResponse aviso) {
        hub.enviar(EVENTO_NUEVO, aviso);
        return null;
    }

    @Override
    public String transferenciaAvisada(AvisoPedidoResponse aviso) {
        hub.enviar(EVENTO_TRANSFERENCIA, aviso);
        return null;
    }

    @Override
    public void transferenciaRevisada(AvisoPedidoResponse aviso, NotificacionEnviada avisada) {
        cerrado(aviso);
    }

    @Override
    public void avisoCerrado(AvisoPedidoResponse aviso, NotificacionEnviada nuevo) {
        cerrado(aviso);
    }

    private void cerrado(AvisoPedidoResponse aviso) {
        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("idPedido", aviso.idPedido());
        datos.put("estado", aviso.estado());
        datos.put("tomadoPor", aviso.tomadoPor());
        hub.enviar(EVENTO_CERRADO, datos);
    }
}
