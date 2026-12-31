package com.seminario.heladeria.notificacion.cliente;

import com.seminario.heladeria.dto.response.AvisoClienteResponse;
import com.seminario.heladeria.entity.EstadoPedido;
import com.seminario.heladeria.entity.TipoNotificacion;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/**
 * The customer-facing words of each alert (voseo, short sentences), shared by e-mail and push so
 * both say the same thing. The WhatsApp texts of the panel live in the web (lib/avisos-cliente.ts).
 */
public final class TextosCliente {

    private TextosCliente() {}

    /** Subject of the e-mail and title of the push notification. */
    public static String titulo(AvisoClienteResponse a, TipoNotificacion tipo) {
        return switch (tipo) {
            case ACEPTADO -> "¡Aceptamos tu pedido " + a.etiqueta() + "!";
            case LISTO -> "Tu pedido " + a.etiqueta() + " está listo para retirar";
            case EN_CAMINO -> "Tu pedido " + a.etiqueta() + " está en camino";
            case CANCELADO -> rechazado(a)
                    ? "No pudimos cobrar tu pedido " + a.etiqueta()
                    : "Cancelamos tu pedido " + a.etiqueta();
            case TRANSF_NO_VISTA -> "Todavía no vemos tu transferencia del pedido " + a.etiqueta();
            default -> "Novedades de tu pedido " + a.etiqueta();
        };
    }

    /** One or two short sentences: what happened and what comes next. */
    public static String cuerpo(AvisoClienteResponse a, TipoNotificacion tipo) {
        return switch (tipo) {
            case ACEPTADO -> "Ya lo estamos preparando. " + (a.esDelivery()
                    ? "Te avisamos cuando salga para tu casa."
                    : "Te avisamos cuando esté listo para retirar.");
            case LISTO -> "Ya podés pasar a buscarlo por el local.";
            case EN_CAMINO -> a.direccion() != null
                    ? "Ya salió para " + a.direccion() + "."
                    : "Ya salió para tu casa.";
            case CANCELADO -> {
                String base = rechazado(a)
                        ? "El pago no se acreditó y el pedido quedó sin efecto."
                        : "Tuvimos que cancelarlo.";
                yield a.motivo() == null || a.motivo().isBlank() ? base : base + " Motivo: " + a.motivo().trim();
            }
            case TRANSF_NO_VISTA -> "Buscamos los " + precio(a.total()) + " en la cuenta y todavía no llegaron. Fijate que "
                    + "la transferencia haya salido y avisanos de nuevo desde Mis pedidos. Tu pedido sigue reservado.";
            default -> "Mirá el estado de tu pedido en la web.";
        };
    }

    /** "$ 12.500" (or "$ 1.234,50" when it has cents), like formatPrice() in the web. */
    public static String precio(BigDecimal monto) {
        if (monto == null) return "";
        DecimalFormatSymbols simbolos = new DecimalFormatSymbols(Locale.forLanguageTag("es-AR"));
        simbolos.setGroupingSeparator('.');
        simbolos.setDecimalSeparator(',');
        boolean conCentavos = monto.stripTrailingZeros().scale() > 0;
        DecimalFormat formato = new DecimalFormat(conCentavos ? "#,##0.00" : "#,##0", simbolos);
        formato.setRoundingMode(RoundingMode.HALF_UP);
        return "$ " + formato.format(monto);
    }

    private static boolean rechazado(AvisoClienteResponse a) {
        return EstadoPedido.RECHAZADO.name().equals(a.estado());
    }
}
