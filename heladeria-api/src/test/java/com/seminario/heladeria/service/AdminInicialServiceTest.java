package com.seminario.heladeria.service;

import com.seminario.heladeria.entity.Usuario;
import com.seminario.heladeria.exception.BusinessRuleException;
import com.seminario.heladeria.repository.UsuarioRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
@Sql("/test-seed.sql")
class AdminInicialServiceTest {

    @Autowired
    private AdminInicialService service;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void crear_shouldCreateActiveAdministratorWithHashedPassword() {
        Usuario admin = service.crear("  Duenio@RumbaHabana.com.ar ", "Helado2026");

        Usuario guardado = usuarioRepository.findByEmail("duenio@rumbahabana.com.ar").orElseThrow();
        assertThat(guardado.getIdUsuario()).isEqualTo(admin.getIdUsuario());
        assertThat(guardado.getActivo()).isTrue();
        assertThat(guardado.getRol().getNombreRol()).isEqualToIgnoringCase("Administrador");
        assertThat(guardado.getClave()).isNotEqualTo("Helado2026");
        assertThat(passwordEncoder.matches("Helado2026", guardado.getClave())).isTrue();
    }

    @Test
    void crear_shouldRejectExistingEmail() {
        service.crear("duenio@rumbahabana.com.ar", "Helado2026");

        assertThatThrownBy(() -> service.crear("DUENIO@rumbahabana.com.ar", "OtraClave99"))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Ya existe");
    }

    @Test
    void crear_shouldRejectWeakPasswordAndInvalidEmail() {
        assertThatThrownBy(() -> service.crear("duenio@rumbahabana.com.ar", "corta1"))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> service.crear("duenio@rumbahabana.com.ar", "sinnumeros"))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> service.crear("no-es-un-email", "Helado2026"))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> service.crear("duenio@rumbahabana.com.ar", null))
                .isInstanceOf(BusinessRuleException.class);
    }
}
