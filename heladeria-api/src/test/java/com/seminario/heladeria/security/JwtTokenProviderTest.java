package com.seminario.heladeria.security;

import com.seminario.heladeria.entity.Rol;
import com.seminario.heladeria.entity.Usuario;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The token must be accepted by the same decoder SecurityConfig builds, whatever the secret length.
 * A 64-character secret (openssl rand -hex 32, the one recommended for production) used to produce
 * HS512 tokens that the HS256 decoder rejected: nobody could log in.
 */
class JwtTokenProviderTest {

    @ParameterizedTest
    @ValueSource(ints = {32, 48, 64, 96})
    void tokenIsAcceptedByTheDecoder_forAnySecretLength(int largo) {
        String secret = "a".repeat(largo);
        var provider = new JwtTokenProvider(secret, 60_000);
        var decoder = NimbusJwtDecoder.withSecretKey(Keys.hmacShaKeyFor(secret.getBytes())).build();

        Rol rol = new Rol();
        rol.setNombreRol("Administrador");
        Usuario usuario = new Usuario();
        usuario.setIdUsuario(7L);
        usuario.setEmail("admin@rumba.test");
        usuario.setRol(rol);

        Jwt jwt = decoder.decode(provider.generateToken(usuario));

        assertThat(jwt.getHeaders()).containsEntry("alg", "HS256");
        assertThat(jwt.getSubject()).isEqualTo("admin@rumba.test");
        assertThat(jwt.getClaimAsString("rol")).isEqualTo("Administrador");
    }
}
