package com.seminario.heladeria.controller;

import com.seminario.heladeria.dto.request.LoginRequest;
import com.seminario.heladeria.dto.request.RegisterRequest;
import com.seminario.heladeria.dto.response.AuthResponse;
import com.seminario.heladeria.dto.response.UsuarioResponse;
import com.seminario.heladeria.entity.Usuario;
import com.seminario.heladeria.exception.BusinessRuleException;
import com.seminario.heladeria.exception.TooManyRequestsException;
import com.seminario.heladeria.security.LoginRateLimiter;
import com.seminario.heladeria.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final LoginRateLimiter loginRateLimiter;

    public AuthController(AuthService authService, LoginRateLimiter loginRateLimiter) {
        this.authService = authService;
        this.loginRateLimiter = loginRateLimiter;
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request,
                                              HttpServletRequest httpRequest) {
        String ip = httpRequest.getRemoteAddr();
        if (loginRateLimiter.estaBloqueado(ip, request.getEmail())) {
            throw new TooManyRequestsException("Demasiados intentos fallidos. Probá de nuevo en "
                    + loginRateLimiter.getVentanaSegundos() + " segundos.");
        }
        try {
            AuthResponse response = authService.login(request);
            loginRateLimiter.reiniciar(ip, request.getEmail());
            return ResponseEntity.ok(response);
        } catch (BusinessRuleException e) {
            loginRateLimiter.registrarFallo(ip, request.getEmail());
            throw e;
        }
    }

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request,
                                                 HttpServletRequest httpRequest) {
        String ip = httpRequest.getRemoteAddr();
        if (loginRateLimiter.registroBloqueado(ip)) {
            throw new TooManyRequestsException("Se crearon muchas cuentas desde esta conexión. Probá de nuevo en "
                    + loginRateLimiter.getVentanaSegundos() + " segundos.");
        }
        loginRateLimiter.contarRegistro(ip);
        return ResponseEntity.ok(authService.register(request));
    }

    @GetMapping("/me")
    public ResponseEntity<UsuarioResponse> me(@AuthenticationPrincipal Usuario usuario) {
        return ResponseEntity.ok(authService.getCurrentUser(usuario));
    }
}
