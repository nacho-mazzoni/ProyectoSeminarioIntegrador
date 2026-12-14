package com.seminario.heladeria.notificacion.cliente;

import com.seminario.heladeria.dto.response.AvisoClienteResponse;
import com.seminario.heladeria.entity.TipoNotificacion;

/**
 * The e-mail of a customer alert, in HTML and plain text. Brand colours inline (e-mail clients
 * ignore stylesheets): crema background, chocolate text, a caramel band; no gradients, no images
 * (many clients block them). Every value that comes from the order is escaped.
 */
public final class EmailPlantilla {

    private static final String CHOCOLATE = "#573522";
    private static final String CREMA = "#EBDCC2";
    private static final String CREMA_CLARO = "#F6EFE0";
    private static final String CARAMELO = "#BD8B5A";
    private static final String TERRACOTA = "#9C4429";

    private EmailPlantilla() {}

    public record Email(String asunto, String texto, String html) {}

    /**
     * @param urlPedidos link to /orders; null when the public URL of the web is not configured
     */
    public static Email armar(AvisoClienteResponse a, TipoNotificacion tipo, String urlPedidos) {
        String titulo = TextosCliente.titulo(a, tipo);
        String cuerpo = TextosCliente.cuerpo(a, tipo);
        String entrega = a.esDelivery()
                ? "Delivery" + (a.direccion() != null ? " a " + a.direccion() : "")
                : "Retiro en el local";
        String total = TextosCliente.precio(a.total());

        StringBuilder texto = new StringBuilder()
                .append(titulo).append("\n\n")
                .append(cuerpo).append("\n\n")
                .append("Pedido ").append(a.etiqueta());
        if (a.numeroSeguimiento() != null) texto.append(" · Seguimiento ").append(a.numeroSeguimiento());
        texto.append("\n");
        for (String item : a.items()) texto.append("- ").append(item).append("\n");
        texto.append("Total: ").append(total).append("\n")
                .append(entrega).append("\n");
        if (urlPedidos != null) texto.append("\nSeguí tu pedido: ").append(urlPedidos).append("\n");
        texto.append("\nRumba Habana · Helados artesanales");

        boolean malaNoticia = tipo == TipoNotificacion.CANCELADO;
        StringBuilder items = new StringBuilder();
        for (String item : a.items()) {
            items.append("<tr><td style=\"padding:4px 0;color:").append(CHOCOLATE).append(";font-size:14px;\">")
                    .append(e(item)).append("</td></tr>");
        }
        String boton = urlPedidos == null ? "" : """
                <tr><td style="padding:8px 32px 28px;">
                  <a href="%s" style="display:inline-block;background:%s;color:%s;text-decoration:none;font-weight:bold;font-size:15px;padding:12px 24px;border-radius:999px;">Seguí tu pedido</a>
                </td></tr>""".formatted(e(urlPedidos), CHOCOLATE, CREMA_CLARO);

        String html = """
                <!DOCTYPE html>
                <html lang="es"><head><meta charset="UTF-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>%s</title></head>
                <body style="margin:0;padding:0;background:%s;">
                <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" style="background:%s;padding:24px 12px;font-family:'DM Sans',Arial,Helvetica,sans-serif;">
                <tr><td align="center">
                <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" style="max-width:520px;background:%s;border-radius:16px;overflow:hidden;">
                  <tr><td style="background:%s;height:8px;line-height:8px;font-size:0;">&nbsp;</td></tr>
                  <tr><td style="padding:28px 32px 4px;">
                    <p style="margin:0;font-family:Georgia,'Playfair Display',serif;font-size:22px;font-style:italic;color:%s;">Rumba Habana</p>
                  </td></tr>
                  <tr><td style="padding:12px 32px 0;">
                    <h1 style="margin:0;font-family:Georgia,'Playfair Display',serif;font-size:24px;line-height:1.25;color:%s;">%s</h1>
                    <p style="margin:12px 0 0;font-size:16px;line-height:1.5;color:%s;">%s</p>
                  </td></tr>
                  <tr><td style="padding:20px 32px 8px;">
                    <p style="margin:0 0 6px;font-size:12px;letter-spacing:.08em;text-transform:uppercase;color:%s;">Pedido %s%s</p>
                    <table role="presentation" width="100%%" cellpadding="0" cellspacing="0">%s</table>
                    <p style="margin:12px 0 0;padding-top:12px;border-top:1px solid %s;font-size:15px;color:%s;"><strong>Total: %s</strong><br><span style="font-size:14px;">%s</span></p>
                  </td></tr>
                  %s
                  <tr><td style="padding:16px 32px 24px;font-size:12px;color:%s;">Recibís este mail porque hiciste un pedido en Rumba Habana. Podés dejar de recibir estos avisos desde tu perfil.</td></tr>
                </table>
                </td></tr></table>
                </body></html>
                """.formatted(
                e(titulo), CREMA, CREMA, CREMA_CLARO,
                malaNoticia ? TERRACOTA : CARAMELO,
                CHOCOLATE,
                malaNoticia ? TERRACOTA : CHOCOLATE, e(titulo),
                CHOCOLATE, e(cuerpo),
                CHOCOLATE, e(a.etiqueta()),
                a.numeroSeguimiento() == null ? "" : " · " + e(a.numeroSeguimiento()),
                items,
                CREMA, CHOCOLATE, e(total), e(entrega),
                boton,
                CHOCOLATE);
        return new Email(titulo, texto.toString(), html);
    }

    /** HTML escape of a value that comes from the order or the customer. */
    static String e(String s) {
        if (s == null) return "";
        StringBuilder r = new StringBuilder(s.length());
        for (char c : s.toCharArray()) {
            switch (c) {
                case '&' -> r.append("&amp;");
                case '<' -> r.append("&lt;");
                case '>' -> r.append("&gt;");
                case '"' -> r.append("&quot;");
                case '\'' -> r.append("&#39;");
                default -> r.append(c);
            }
        }
        return r.toString();
    }
}
