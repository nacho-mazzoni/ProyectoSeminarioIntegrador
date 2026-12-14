package com.seminario.heladeria.notificacion.telegram;

import com.seminario.heladeria.entity.Usuario;
import com.seminario.heladeria.exception.BusinessRuleException;
import com.seminario.heladeria.exception.ResourceNotFoundException;
import com.seminario.heladeria.repository.UsuarioRepository;
import com.seminario.heladeria.service.AdminService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Set;

/**
 * The "Tomar pedido" button of a Telegram alert. Only presses from the configured group and from
 * Telegram users linked to an active ADMINISTRADOR or CAJERO ({@code TELEGRAM_USUARIOS}) count.
 * Returns the short text shown to the person who pressed it.
 */
@Slf4j
@Component
public class TelegramTomaHandler {

    static final String PREFIJO = "tomar:";
    private static final Set<String> ROLES_STAFF = Set.of("ADMINISTRADOR", "CAJERO");

    private final TelegramNotificador telegram;
    private final UsuarioRepository usuarioRepository;
    private final AdminService adminService;

    public TelegramTomaHandler(TelegramNotificador telegram, UsuarioRepository usuarioRepository,
                               AdminService adminService) {
        this.telegram = telegram;
        this.usuarioRepository = usuarioRepository;
        this.adminService = adminService;
    }

    public String procesar(String chatId, long idUsuarioTelegram, String datos) {
        if (!telegram.getChatId().equals(chatId)) {
            log.warn("Telegram: botón ignorado desde el chat {} (no es el grupo configurado)", chatId);
            return "Este botón no funciona en este chat.";
        }
        if (datos == null || !datos.startsWith(PREFIJO)) {
            return null;
        }
        long idPedido;
        try {
            idPedido = Long.parseLong(datos.substring(PREFIJO.length()));
        } catch (NumberFormatException e) {
            return null;
        }
        String email = telegram.emailDe(idUsuarioTelegram);
        if (email == null) {
            log.info("Telegram: el usuario {} quiso tomar el pedido {} pero no está vinculado", idUsuarioTelegram, idPedido);
            return "Tu usuario de Telegram (" + idUsuarioTelegram + ") no está vinculado al panel. "
                    + "Pasale este número al administrador o tomá el pedido desde la computadora.";
        }
        Usuario usuario = usuarioRepository.findByEmail(email).orElse(null);
        if (usuario == null || !Boolean.TRUE.equals(usuario.getActivo()) || usuario.getRol() == null
                || !ROLES_STAFF.contains(usuario.getRol().getNombreRol().trim().toUpperCase(Locale.ROOT))) {
            log.warn("Telegram: el usuario vinculado {} no existe, está inactivo o no es del staff", email);
            return "Tu usuario no puede tomar pedidos.";
        }
        try {
            adminService.tomarPedido(idPedido, usuario);
            return "Listo: el pedido #" + idPedido + " es tuyo.";
        } catch (BusinessRuleException | ResourceNotFoundException e) {
            return e.getMessage();
        }
    }
}
