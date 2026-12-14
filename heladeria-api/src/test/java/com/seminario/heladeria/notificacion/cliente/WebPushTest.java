package com.seminario.heladeria.notificacion.cliente;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.interfaces.ECPublicKey;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WebPushTest {

    private static final Base64.Encoder B64 = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder D64 = Base64.getUrlDecoder();

    /** RFC 8291, Appendix A: the same keys and salt must give exactly the published message. */
    @Test
    void cifrar_coincideConElEjemploDelRfc8291() throws Exception {
        byte[] texto = "When I grow up, I want to be a watermelon".getBytes(StandardCharsets.UTF_8);
        KeyPair as = new KeyPair(
                WebPush.publica(D64.decode("BP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A8")),
                WebPush.privada(D64.decode("yfWPiYE-n46HLnH0KqZOF1fJJU3MYrct3AELtAQ-oRw")));
        byte[] uaPublica = D64.decode("BCVxsr7N_eNgVRqvHtD0zTZsEc6-VV-JvLexhqUzORcxaOzi6-AYWXvTBHm4bjyPjs7Vd8pZGH6SRpkNtoIAiw4");
        byte[] auth = D64.decode("BTBZMqHH6r4Tts7J_aSIgg");
        byte[] salt = D64.decode("DGv6ra1nlYgDCS1FRnbzlw");

        byte[] cifrado = WebPush.cifrar(texto, uaPublica, auth, as, salt);

        assertThat(B64.encodeToString(cifrado)).isEqualTo(
                "DGv6ra1nlYgDCS1FRnbzlwAAEABBBP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A_yl95bQpu6cVPTpK4Mqgkf1CXztLVBSt2Ks3oZwbuwXPXLWyouBWLVWGNWQexSgSxsj_Qulcy4a-fN");
    }

    @Test
    void cifrar_mensajeDemasiadoLargo() {
        assertThatThrownBy(() -> WebPush.cifrar(new byte[WebPush.MAX_PAYLOAD + 1],
                "BCVxsr7N_eNgVRqvHtD0zTZsEc6-VV-JvLexhqUzORcxaOzi6-AYWXvTBHm4bjyPjs7Vd8pZGH6SRpkNtoIAiw4",
                "BTBZMqHH6r4Tts7J_aSIgg"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void autorizacionVapid_esUnJwtEs256FirmadoConLaClave() throws Exception {
        KeyPairGenerator gen = KeyPairGenerator.getInstance("EC");
        gen.initialize(WebPush.P256);
        KeyPair par = gen.generateKeyPair();
        String publica = B64.encodeToString(WebPush.bytes((ECPublicKey) par.getPublic()));
        java.security.interfaces.ECPrivateKey priv = (java.security.interfaces.ECPrivateKey) par.getPrivate();
        byte[] d = priv.getS().toByteArray();
        byte[] d32 = new byte[32];
        System.arraycopy(d, Math.max(0, d.length - 32), d32, Math.max(0, 32 - d.length), Math.min(32, d.length));
        String privada = B64.encodeToString(d32);
        WebPush.validarClaves(publica, privada);

        String header = WebPush.autorizacionVapid("https://fcm.googleapis.com/fcm/send/abc", "mailto:a@b.c",
                publica, privada, 1_900_000_000L);

        assertThat(header).startsWith("vapid t=").endsWith(", k=" + publica);
        String jwt = header.substring("vapid t=".length(), header.indexOf(", k="));
        String[] partes = jwt.split("\\.");
        assertThat(new String(D64.decode(partes[1]), StandardCharsets.UTF_8))
                .isEqualTo("{\"aud\":\"https://fcm.googleapis.com\",\"exp\":1900000000,\"sub\":\"mailto:a@b.c\"}");
        Signature verificar = Signature.getInstance("SHA256withECDSAinP1363Format");
        verificar.initVerify(par.getPublic());
        verificar.update((partes[0] + "." + partes[1]).getBytes(StandardCharsets.US_ASCII));
        assertThat(verificar.verify(D64.decode(partes[2]))).isTrue();
    }

    @Test
    void claveDeNavegador() {
        assertThat(WebPush.claveDeNavegadorValida(
                "BCVxsr7N_eNgVRqvHtD0zTZsEc6-VV-JvLexhqUzORcxaOzi6-AYWXvTBHm4bjyPjs7Vd8pZGH6SRpkNtoIAiw4",
                "BTBZMqHH6r4Tts7J_aSIgg")).isTrue();
        assertThat(WebPush.claveDeNavegadorValida("AAAA", "BTBZMqHH6r4Tts7J_aSIgg")).isFalse();
        assertThat(WebPush.claveDeNavegadorValida(
                "BCVxsr7N_eNgVRqvHtD0zTZsEc6-VV-JvLexhqUzORcxaOzi6-AYWXvTBHm4bjyPjs7Vd8pZGH6SRpkNtoIAiw4", "AAAA")).isFalse();
    }

    @Test
    void soloAceptaServiciosDePushConocidos() {
        assertThat(PushSuscripcionService.endpointPermitido("https://fcm.googleapis.com/fcm/send/xyz")).isTrue();
        assertThat(PushSuscripcionService.endpointPermitido("https://updates.push.services.mozilla.com/wpush/v2/x")).isTrue();
        assertThat(PushSuscripcionService.endpointPermitido("https://web.push.apple.com/QWERTY")).isTrue();
        assertThat(PushSuscripcionService.endpointPermitido("https://wns2-par02p.notify.windows.com/w/?token=1")).isTrue();
        assertThat(PushSuscripcionService.endpointPermitido("http://fcm.googleapis.com/fcm/send/xyz")).isFalse();
        assertThat(PushSuscripcionService.endpointPermitido("https://localhost:8080/api/admin")).isFalse();
        assertThat(PushSuscripcionService.endpointPermitido("https://fcm.googleapis.com.evil.com/x")).isFalse();
        assertThat(PushSuscripcionService.endpointPermitido("https://evilpush.services.mozilla.com.attacker.io/")).isFalse();
        assertThat(PushSuscripcionService.endpointPermitido("https://user@fcm.googleapis.com/x")).isFalse();
        assertThat(PushSuscripcionService.endpointPermitido("https://fcm.googleapis.com:8443/x")).isFalse();
        assertThat(PushSuscripcionService.endpointPermitido(null)).isFalse();
    }
}
