package com.seminario.heladeria.service;

import com.seminario.heladeria.entity.Rol;
import com.seminario.heladeria.entity.Usuario;
import com.seminario.heladeria.exception.BusinessRuleException;
import com.seminario.heladeria.repository.RolRepository;
import com.seminario.heladeria.repository.UsuarioRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Creates administrator accounts. The panel refuses the Administrador role, so this is the only way to
 * create one: it is run from the server shell ({@code deploy/crear-admin.sh}, see AdminInicialRunner).
 */
@Service
public class AdminInicialService {

    /** Same rule as registration and the users panel. */
    private static final Pattern PASSWORD = Pattern.compile("^(?=.*[A-Za-z])(?=.*\\d).{8,}$");
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private final UsuarioRepository usuarioRepository;
    private final RolRepository rolRepository;
    private final PasswordEncoder passwordEncoder;

    public AdminInicialService(UsuarioRepository usuarioRepository, RolRepository rolRepository,
                               PasswordEncoder passwordEncoder) {
        this.usuarioRepository = usuarioRepository;
        this.rolRepository = rolRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public Usuario crear(String emailIngresado, String password) {
        String email = emailIngresado == null ? "" : emailIngresado.trim().toLowerCase(Locale.ROOT);
        if (!EMAIL.matcher(email).matches()) {
            throw new BusinessRuleException("El email no es válido");
        }
        if (password == null || !PASSWORD.matcher(password).matches()) {
            throw new BusinessRuleException("La contraseña debe tener al menos 8 caracteres, letras y números");
        }
        if (usuarioRepository.findByEmail(email).isPresent()) {
            throw new BusinessRuleException("Ya existe un usuario con el email " + email);
        }
        Rol rol = rolRepository.findAll().stream()
                .filter(r -> "ADMINISTRADOR".equalsIgnoreCase(r.getNombreRol().trim()))
                .findFirst()
                .orElseThrow(() -> new BusinessRuleException("No existe el rol Administrador (¿corrió la migración V2?)"));

        Usuario usuario = new Usuario();
        usuario.setEmail(email);
        usuario.setClave(passwordEncoder.encode(password));
        usuario.setActivo(true);
        usuario.setRol(rol);
        return usuarioRepository.save(usuario);
    }
}
