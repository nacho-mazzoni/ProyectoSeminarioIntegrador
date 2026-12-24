package com.seminario.heladeria.security;

import com.seminario.heladeria.entity.Usuario;
import com.seminario.heladeria.repository.UsuarioRepository;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class CustomJwtAuthenticationConverter implements Converter<Jwt, UsernamePasswordAuthenticationToken> {

    private final UsuarioRepository usuarioRepository;

    public CustomJwtAuthenticationConverter(UsuarioRepository usuarioRepository) {
        this.usuarioRepository = usuarioRepository;
    }

    @Override
    public UsernamePasswordAuthenticationToken convert(Jwt jwt) {
        String email = jwt.getClaimAsString("email");
        if (email == null) throw sesionInvalida();

        Usuario usuario = usuarioRepository.findByEmail(email).orElse(null);
        if (usuario == null || !Boolean.TRUE.equals(usuario.getActivo())) throw sesionInvalida();

        // Tokens issued before versions existed count as version 0.
        Number version = jwt.getClaim(JwtTokenProvider.VERSION_SESION);
        if ((version == null ? 0 : version.intValue()) != usuario.getVersionSesion()) throw sesionInvalida();

        String roleName = usuario.getRol().getNombreRol().trim().toUpperCase();
        if (!List.of("CLIENTE", "CAJERO", "ADMINISTRADOR").contains(roleName)) throw sesionInvalida();
        List<SimpleGrantedAuthority> authorities =
                List.of(new SimpleGrantedAuthority("ROLE_" + roleName));

        return new UsernamePasswordAuthenticationToken(usuario, jwt, authorities);
    }

    /** Answered as a 401; returning null would break the filter with a 500. */
    private static InvalidBearerTokenException sesionInvalida() {
        return new InvalidBearerTokenException("La sesión ya no es válida");
    }
}
