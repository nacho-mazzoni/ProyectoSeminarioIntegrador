package com.seminario.heladeria.notificacion.telegram;

import com.seminario.heladeria.dto.response.AvisoPedidoResponse;
import com.seminario.heladeria.service.AdminService;

import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Texts of the staff Telegram group (HTML parse mode, Argentine Spanish). */
public final class TelegramMensajes {

    private static final ZoneId ZONA = ZoneId.of("America/Argentina/Buenos_Aires");
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm").withZone(ZONA);

    private TelegramMensajes() {}

    public static String nuevo(AvisoPedidoResponse a, String urlPanel) {
        StringBuilder sb = new StringBuilder();
        sb.append("🍦 <b>Pedido nuevo ").append(a.etiqueta()).append("</b>\n");
        if ("delivery".equalsIgnoreCase(a.metodoEntrega())) {
            sb.append("🛵 <b>Delivery</b>");
            if (a.zona() != null) sb.append(" · ").append(esc(a.zona()));
            sb.append('\n');
            if (a.direccion() != null) sb.append("📍 ").append(esc(a.direccion())).append('\n');
        } else {
            sb.append("🏪 <b>Retira en el local</b>\n");
        }
        sb.append('\n');
        for (String item : a.items()) {
            sb.append("• ").append(esc(item)).append('\n');
        }
        sb.append('\n');
        sb.append("💵 <b>").append(precio(a.total())).append("</b> · ").append(pago(a)).append('\n');
        sb.append("🕐 ").append(hora(a.fecha()));
        if (a.numeroSeguimiento() != null) sb.append(" · <code>").append(esc(a.numeroSeguimiento())).append("</code>");
        sb.append(enlace(a, urlPanel));
        return sb.toString();
    }

    /** The customer says the transfer was sent: only a person looking at the account can confirm it. */
    public static String transferencia(AvisoPedidoResponse a, String urlPanel) {
        StringBuilder sb = new StringBuilder();
        sb.append("💸 <b>Revisar transferencia · Pedido ").append(a.etiqueta()).append("</b>\n\n");
        sb.append("El cliente avisó que transfirió <b>").append(precio(a.total())).append("</b>.\n");
        sb.append("Mirá la cuenta y confirmala en el panel: hasta entonces el pedido no se prepara.\n\n");
        if (a.transferenciaAvisadaEn() != null) sb.append("🕐 ").append(hora(a.transferenciaAvisadaEn())).append(" · ");
        sb.append(a.numeroSeguimiento() == null ? a.etiqueta() : "<code>" + esc(a.numeroSeguimiento()) + "</code>");
        sb.append(enlace(a, urlPanel));
        return sb.toString();
    }

    /** Line appended to the transfer message once somebody checked it. */
    public static String cierreTransferencia(AvisoPedidoResponse a, Instant cuando) {
        String estado = a.estado() == null ? "" : a.estado();
        return switch (estado) {
            case "PENDIENTE" -> "🔎 <b>Todavía no llegó</b>, le avisamos al cliente · " + hora(cuando);
            case "CANCELADO", "RECHAZADO" -> "❌ <b>Pedido cancelado</b> · " + hora(cuando);
            default -> "✅ <b>Transferencia confirmada</b> · " + hora(cuando);
        };
    }

    public static String transferenciaEscalada(AvisoPedidoResponse a, Instant ahora) {
        long minutos = Math.max(1, Duration.between(a.transferenciaAvisadaEn(), ahora).toMinutes());
        return "⚠️ <b>Nadie revisó la transferencia del pedido " + a.etiqueta() + "</b> (" + minutos
                + " min). El cliente está esperando.";
    }

    private static String enlace(AvisoPedidoResponse a, String urlPanel) {
        if (urlPanel == null || urlPanel.isBlank()) return "";
        String q = a.numeroSeguimiento() != null ? a.numeroSeguimiento() : String.valueOf(a.idPedido());
        return "\n🔗 " + esc(urlPanel.replaceAll("/+$", "")) + "/admin/pedidos?q=" + URLEncoder.encode(q, StandardCharsets.UTF_8);
    }

    /** Line appended to the original message when the alert is closed. */
    public static String cierre(AvisoPedidoResponse a, Instant cuando) {
        if (a.tomadoPor() != null) {
            return "✅ <b>Tomado por " + esc(AdminService.nombreCorto(a.tomadoPor())) + "</b> · " + hora(cuando);
        }
        String estado = a.estado() == null ? "" : a.estado();
        return switch (estado) {
            case "EN_PREPARACION" -> "👩‍🍳 <b>En preparación</b> · " + hora(cuando);
            case "LISTO_PARA_RETIRO" -> "📦 <b>Listo para retirar</b> · " + hora(cuando);
            case "EN_CAMINO" -> "🛵 <b>En camino</b> · " + hora(cuando);
            case "ENTREGADO" -> "📦 <b>Entregado</b> · " + hora(cuando);
            case "CANCELADO" -> "❌ <b>Cancelado</b> · " + hora(cuando);
            case "RECHAZADO" -> "❌ <b>Rechazado</b> · " + hora(cuando);
            default -> "➡️ <b>Atendido</b> · " + hora(cuando);
        };
    }

    public static String escalado(AvisoPedidoResponse a, Instant ahora) {
        long minutos = Math.max(1, Duration.between(a.fecha(), ahora).toMinutes());
        return "⚠️ <b>Pedido " + a.etiqueta() + " sin atender</b> (" + minutos + " min). ¿Alguien lo puede tomar?";
    }

    static String pago(AvisoPedidoResponse a) {
        if ("mercado_pago".equals(a.metodoPago())) return "Mercado Pago, <b>pagado</b>";
        if ("transferencia".equals(a.metodoPago())) return "Transferencia, <b>confirmada</b>";
        if ("efectivo".equals(a.metodoPago())) return "Efectivo, <b>a cobrar</b>";
        return a.metodoPago() == null ? "sin pago" : esc(a.metodoPago());
    }

    static String precio(BigDecimal monto) {
        if (monto == null) return "$0";
        DecimalFormat f = new DecimalFormat("#,##0.##", DecimalFormatSymbols.getInstance(Locale.forLanguageTag("es-AR")));
        return "$" + f.format(monto);
    }

    static String hora(Instant instante) {
        return instante == null ? "" : HORA.format(instante);
    }

    /** Escapes the three characters Telegram's HTML mode cares about. */
    static String esc(String texto) {
        if (texto == null) return "";
        return texto.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
