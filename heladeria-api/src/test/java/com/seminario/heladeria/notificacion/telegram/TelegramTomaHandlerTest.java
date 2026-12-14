package com.seminario.heladeria.notificacion.telegram;

import com.seminario.heladeria.entity.Rol;
import com.seminario.heladeria.entity.Usuario;
import com.seminario.heladeria.exception.BusinessRuleException;
import com.seminario.heladeria.repository.UsuarioRepository;
import com.seminario.heladeria.service.AdminService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

/** The "Tomar" button only works from the staff group and for linked, active staff users. */
@ExtendWith(MockitoExtension.class)
class TelegramTomaHandlerTest {

    @Mock private TelegramClient client;
    @Mock private UsuarioRepository usuarioRepository;
    @Mock private AdminService adminService;

    private TelegramTomaHandler handler;
    private Usuario cajero;

    @BeforeEach
    void setUp() {
        TelegramNotificador telegram = new TelegramNotificador(client, "-100123", "", 1, 0, true,
                "111:cajero@rumba.com,222:cliente@test.com");
        handler = new TelegramTomaHandler(telegram, usuarioRepository, adminService);
        cajero = usuario("cajero@rumba.com", "Cajero");
    }

    private static Usuario usuario(String email, String rol) {
        Rol r = new Rol();
        r.setNombreRol(rol);
        Usuario u = new Usuario();
        u.setIdUsuario(5L);
        u.setEmail(email);
        u.setActivo(true);
        u.setRol(r);
        return u;
    }

    @Test
    void staffVinculado_tomaElPedido() {
        when(usuarioRepository.findByEmail("cajero@rumba.com")).thenReturn(Optional.of(cajero));

        String respuesta = handler.procesar("-100123", 111L, "tomar:9");

        assertThat(respuesta).contains("es tuyo");
        verify(adminService).tomarPedido(9L, cajero);
    }

    @Test
    void otroChat_seIgnora() {
        assertThat(handler.procesar("-999", 111L, "tomar:9")).contains("no funciona");
        verifyNoInteractions(adminService);
    }

    @Test
    void usuarioSinVincular_recibeSuIdParaVincularse() {
        assertThat(handler.procesar("-100123", 333L, "tomar:9")).contains("333").contains("no está vinculado");
        verifyNoInteractions(adminService);
    }

    @Test
    void usuarioVinculadoQueNoEsStaff_noPuede() {
        when(usuarioRepository.findByEmail("cliente@test.com")).thenReturn(Optional.of(usuario("cliente@test.com", "Cliente")));

        assertThat(handler.procesar("-100123", 222L, "tomar:9")).contains("no puede");
        verifyNoInteractions(adminService);
    }

    @Test
    void siYaLoTomoOtro_loDice() {
        when(usuarioRepository.findByEmail("cajero@rumba.com")).thenReturn(Optional.of(cajero));
        when(adminService.tomarPedido(anyLong(), any())).thenThrow(new BusinessRuleException("Ya lo tomó admin"));

        assertThat(handler.procesar("-100123", 111L, "tomar:9")).isEqualTo("Ya lo tomó admin");
    }
}
