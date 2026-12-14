package com.seminario.heladeria.notificacion.cliente;

import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.interfaces.ECPublicKey;
import java.security.spec.*;
import java.util.Arrays;
import java.util.Base64;

/**
 * Web Push with the JDK alone: message encryption (RFC 8291, "aes128gcm" of RFC 8188) and the
 * VAPID authorization header (RFC 8292, ES256 JWT). No extra dependency.
 */
public final class WebPush {

    /** P-256 curve parameters. */
    static final ECParameterSpec P256;
    /** Record size announced in the header; a push message is a single record. */
    private static final int RS = 4096;
    /** rs - 16 (GCM tag) - 1 (padding delimiter). */
    public static final int MAX_PAYLOAD = RS - 17;

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Base64.Encoder B64URL = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder B64URL_DEC = Base64.getUrlDecoder();

    static {
        try {
            AlgorithmParameters p = AlgorithmParameters.getInstance("EC");
            p.init(new ECGenParameterSpec("secp256r1"));
            P256 = p.getParameterSpec(ECParameterSpec.class);
        } catch (GeneralSecurityException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private WebPush() {}

    /** Encrypts {@code payload} for a browser subscription (its p256dh key and auth secret, base64url). */
    public static byte[] cifrar(byte[] payload, String p256dh, String auth) throws GeneralSecurityException {
        KeyPairGenerator gen = KeyPairGenerator.getInstance("EC");
        gen.initialize(P256, RANDOM);
        byte[] salt = new byte[16];
        RANDOM.nextBytes(salt);
        return cifrar(payload, decodificar(p256dh), decodificar(auth), gen.generateKeyPair(), salt);
    }

    /** RFC 8291 §3 with explicit keys and salt (the test uses the RFC's example values). */
    static byte[] cifrar(byte[] payload, byte[] uaPublica, byte[] authSecret, KeyPair as, byte[] salt)
            throws GeneralSecurityException {
        if (payload.length > MAX_PAYLOAD) {
            throw new IllegalArgumentException("El mensaje push es demasiado largo: " + payload.length + " bytes");
        }
        if (authSecret.length != 16) throw new InvalidKeyException("auth debe tener 16 bytes");
        ECPublicKey uaKey = publica(uaPublica);
        byte[] asPublica = bytes((ECPublicKey) as.getPublic());

        KeyAgreement ka = KeyAgreement.getInstance("ECDH");
        ka.init(as.getPrivate());
        ka.doPhase(uaKey, true);
        byte[] ecdh = ka.generateSecret();

        // IKM = HKDF(auth_secret, ecdh_secret, "WebPush: info" || 0x00 || ua_public || as_public, 32)
        byte[] prkKey = hmac(authSecret, ecdh);
        byte[] ikm = hmac(prkKey, concat(ascii("WebPush: info\0"), uaPublica, asPublica, new byte[]{1}));
        // CEK and NONCE from HKDF(salt, IKM, ...)
        byte[] prk = hmac(salt, ikm);
        byte[] cek = Arrays.copyOf(hmac(prk, concat(ascii("Content-Encoding: aes128gcm\0"), new byte[]{1})), 16);
        byte[] nonce = Arrays.copyOf(hmac(prk, concat(ascii("Content-Encoding: nonce\0"), new byte[]{1})), 12);

        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(cek, "AES"), new GCMParameterSpec(128, nonce));
        byte[] cifrado = cipher.doFinal(concat(payload, new byte[]{2})); // 0x02: last (and only) record

        ByteBuffer header = ByteBuffer.allocate(16 + 4 + 1 + asPublica.length);
        header.put(salt).putInt(RS).put((byte) asPublica.length).put(asPublica);
        return concat(header.array(), cifrado);
    }

    /**
     * The {@code Authorization} header for a push service: "vapid t=&lt;JWT&gt;, k=&lt;public key&gt;".
     *
     * @param endpoint subscription URL (its origin is the JWT audience)
     * @param subject contact of the sender ("mailto:..." or "https://...")
     */
    public static String autorizacionVapid(String endpoint, String subject, String clavePublica,
                                           String clavePrivada, long expiraEpochSegundos)
            throws GeneralSecurityException {
        URI uri = URI.create(endpoint);
        String audiencia = uri.getScheme() + "://" + uri.getHost() + (uri.getPort() == -1 ? "" : ":" + uri.getPort());
        String header = B64URL.encodeToString(ascii("{\"typ\":\"JWT\",\"alg\":\"ES256\"}"));
        String claims = B64URL.encodeToString(("{\"aud\":\"" + json(audiencia) + "\",\"exp\":" + expiraEpochSegundos
                + ",\"sub\":\"" + json(subject) + "\"}").getBytes(StandardCharsets.UTF_8));
        String firmado = header + "." + claims;
        Signature firma = Signature.getInstance("SHA256withECDSAinP1363Format");
        firma.initSign(privada(decodificar(clavePrivada)));
        firma.update(firmado.getBytes(StandardCharsets.US_ASCII));
        String jwt = firmado + "." + B64URL.encodeToString(firma.sign());
        return "vapid t=" + jwt + ", k=" + clavePublica;
    }

    /** Checks a VAPID pair (base64url): a 65-byte uncompressed public point and a 32-byte private scalar. */
    public static void validarClaves(String clavePublica, String clavePrivada) throws GeneralSecurityException {
        publica(decodificar(clavePublica));
        byte[] d = decodificar(clavePrivada);
        if (d.length != 32) throw new InvalidKeyException("La clave privada VAPID debe tener 32 bytes");
        privada(d);
    }

    /** True when {@code p256dh} is a valid P-256 public key and {@code auth} has 16 bytes. */
    public static boolean claveDeNavegadorValida(String p256dh, String auth) {
        try {
            publica(decodificar(p256dh));
            return decodificar(auth).length == 16;
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            return false;
        }
    }

    static ECPublicKey publica(byte[] punto) throws GeneralSecurityException {
        if (punto.length != 65 || punto[0] != 4) {
            throw new InvalidKeyException("Se esperaba un punto P-256 sin comprimir (65 bytes)");
        }
        ECPoint w = new ECPoint(new BigInteger(1, Arrays.copyOfRange(punto, 1, 33)),
                new BigInteger(1, Arrays.copyOfRange(punto, 33, 65)));
        return (ECPublicKey) KeyFactory.getInstance("EC").generatePublic(new ECPublicKeySpec(w, P256));
    }

    static PrivateKey privada(byte[] d) throws GeneralSecurityException {
        return KeyFactory.getInstance("EC").generatePrivate(new ECPrivateKeySpec(new BigInteger(1, d), P256));
    }

    static byte[] bytes(ECPublicKey k) {
        return concat(new byte[]{4}, fijo(k.getW().getAffineX()), fijo(k.getW().getAffineY()));
    }

    static byte[] decodificar(String b64) {
        if (b64 == null) throw new IllegalArgumentException("Clave vacía");
        String s = b64.trim().replace('+', '-').replace('/', '_').replaceAll("=+$", "");
        return B64URL_DEC.decode(s);
    }

    /** 32 bytes, big-endian, unsigned. */
    private static byte[] fijo(BigInteger n) {
        byte[] b = n.toByteArray();
        if (b.length == 32) return b;
        byte[] r = new byte[32];
        if (b.length > 32) System.arraycopy(b, b.length - 32, r, 0, 32);
        else System.arraycopy(b, 0, r, 32 - b.length, b.length);
        return r;
    }

    private static byte[] hmac(byte[] clave, byte[] datos) throws GeneralSecurityException {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(clave, "HmacSHA256"));
        return mac.doFinal(datos);
    }

    private static byte[] ascii(String s) {
        return s.getBytes(StandardCharsets.US_ASCII);
    }

    private static byte[] concat(byte[]... partes) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] p : partes) out.writeBytes(p);
        return out.toByteArray();
    }

    private static String json(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
