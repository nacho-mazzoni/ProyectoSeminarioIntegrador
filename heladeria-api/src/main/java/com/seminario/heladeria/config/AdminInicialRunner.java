package com.seminario.heladeria.config;

import com.seminario.heladeria.entity.Usuario;
import com.seminario.heladeria.service.AdminInicialService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.stereotype.Component;

/**
 * One-shot mode that creates an administrator and exits. It only exists when the process is started
 * with the ADMIN_INICIAL_EMAIL environment variable, which deploy/crear-admin.sh sets together with
 * ADMIN_INICIAL_PASSWORD (typed by the person, never written to disk). The normal API never has them.
 * Flyway has already run when this executes, so on an empty production database it also creates the schema.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "ADMIN_INICIAL_EMAIL")
public class AdminInicialRunner implements ApplicationRunner {

    private final AdminInicialService service;
    private final ConfigurableApplicationContext context;
    private final String email;
    private final String password;

    public AdminInicialRunner(AdminInicialService service, ConfigurableApplicationContext context,
                              @Value("${ADMIN_INICIAL_EMAIL}") String email,
                              @Value("${ADMIN_INICIAL_PASSWORD:}") String password) {
        this.service = service;
        this.context = context;
        this.email = email;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        int codigo;
        try {
            Usuario admin = service.crear(email, password);
            log.info("Administrador creado: {} (id {})", admin.getEmail(), admin.getIdUsuario());
            codigo = 0;
        } catch (RuntimeException e) {
            log.error("No se creó el administrador: {}", e.getMessage());
            codigo = 1;
        }
        int salida = codigo;
        System.exit(SpringApplication.exit(context, () -> salida));
    }
}
