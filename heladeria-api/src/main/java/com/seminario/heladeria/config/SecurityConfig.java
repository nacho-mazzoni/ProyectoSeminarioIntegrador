package com.seminario.heladeria.config;

import com.seminario.heladeria.exception.SecurityErrorHandler;
import com.seminario.heladeria.security.CustomJwtAuthenticationConverter;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfigurationSource;

import javax.crypto.SecretKey;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final CustomJwtAuthenticationConverter jwtConverter;
    private final SecurityErrorHandler securityErrorHandler;
    private final SecretKey secretKey;
    private final CorsConfigurationSource corsConfigurationSource;

    public SecurityConfig(CustomJwtAuthenticationConverter jwtConverter,
                          SecurityErrorHandler securityErrorHandler,
                          @Value("${app.jwt.secret}") String jwtSecret,
                          CorsConfigurationSource corsConfigurationSource) {
        this.jwtConverter = jwtConverter;
        this.securityErrorHandler = securityErrorHandler;
        this.secretKey = Keys.hmacShaKeyFor(jwtSecret.getBytes());
        this.corsConfigurationSource = corsConfigurationSource;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .cors(cors -> cors.configurationSource(corsConfigurationSource))
            .csrf(csrf -> csrf.disable())
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                // The async dispatch of an SSE stream (on timeout/close) carries no token: the
                // original request was already authorized.
                .dispatcherTypeMatchers(DispatcherType.ASYNC).permitAll()
                .requestMatchers("/api/auth/me").authenticated()
                .requestMatchers("/api/auth/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/productos/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/categorias/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/sabores/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/adicionales/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/zonas-envio/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/promociones/**").permitAll()
                .requestMatchers("/api/pagos/notificacion").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/avisos/config").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/tienda/estado").permitAll()
                .requestMatchers("/api/tienda/**").hasAnyRole("ADMINISTRADOR", "CAJERO")
                .requestMatchers("/api/mostrador/**").hasAnyRole("ADMINISTRADOR", "CAJERO")
                .requestMatchers("/api/notificaciones/**").hasAnyRole("ADMINISTRADOR", "CAJERO")
                // Shift history is for administrators; opening, withdrawals and closing are also for cashiers.
                .requestMatchers("/api/caja/turnos", "/api/caja/turnos/*").access(
                        (authentication, context) -> new org.springframework.security.authorization.AuthorizationDecision(
                                "GET".equals(context.getRequest().getMethod())
                                        ? authentication.get().getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMINISTRADOR"))
                                        : authentication.get().getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMINISTRADOR") || a.getAuthority().equals("ROLE_CAJERO"))))
                .requestMatchers("/api/caja/**").hasAnyRole("ADMINISTRADOR", "CAJERO")
                .requestMatchers("/api/jornadas/**").hasAnyRole("ADMINISTRADOR", "CAJERO")
                .requestMatchers("/api/admin/pedidos/**", "/api/admin/productos/**",
                        "/api/admin/promociones/**").hasAnyRole("ADMINISTRADOR", "CAJERO")
                .requestMatchers("/api/admin/**").hasRole("ADMINISTRADOR")
                .requestMatchers("/api/pedidos/**", "/api/carrito/**", "/api/direcciones/**", "/api/clientes/**")
                    .hasRole("CLIENTE")
                .anyRequest().hasAnyRole("CLIENTE", "CAJERO", "ADMINISTRADOR")
            )
            .oauth2ResourceServer(oauth2 -> oauth2
                .authenticationEntryPoint(securityErrorHandler)
                .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtConverter))
            )
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint(securityErrorHandler)
                .accessDeniedHandler(securityErrorHandler)
            );

        return http.build();
    }

    @Bean
    public JwtDecoder jwtDecoder() {
        return NimbusJwtDecoder.withSecretKey(secretKey).build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
