package com.seminario.heladeria.security;

import com.seminario.heladeria.entity.Usuario;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.util.Date;

@Component
public class JwtTokenProvider {

    /** Claim with {@link Usuario#getVersionSesion()} at the time of login. */
    static final String VERSION_SESION = "ver";

    private final SecretKey secretKey;
    private final long expiration;

    public JwtTokenProvider(
            @Value("${app.jwt.secret}") String jwtSecret,
            @Value("${app.jwt.expiration}") long expiration) {
        this.secretKey = Keys.hmacShaKeyFor(jwtSecret.getBytes());
        this.expiration = expiration;
    }

    public String generateToken(Usuario usuario) {
        Date now = new Date();
        return Jwts.builder()
                .subject(usuario.getEmail())
                .claim("email", usuario.getEmail())
                .claim("idUsuario", usuario.getIdUsuario())
                .claim("rol", usuario.getRol().getNombreRol())
                .claim(VERSION_SESION, usuario.getVersionSesion())
                .issuedAt(now)
                .expiration(new Date(now.getTime() + expiration))
                // Always HS256: SecurityConfig's NimbusJwtDecoder only accepts HS256. Without it jjwt
                // picks the algorithm by key length and a secret of 48+ bytes (e.g. openssl rand -hex 32)
                // produced HS384/HS512 tokens that every authenticated request then rejected.
                .signWith(secretKey, Jwts.SIG.HS256)
                .compact();
    }
}
