package com.seminario.heladeria.facturacion;

import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.openssl.jcajce.JcaPEMWriter;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;

import java.io.StringWriter;
import java.math.BigInteger;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;

/** A throwaway self-signed certificate and key (PEM), like the ones ARCA issues for homologation. */
final class ArcaTestUtil {

    record Credencial(String certificadoPem, String clavePem, KeyPair par) {}

    private ArcaTestUtil() {}

    static Credencial credencial() throws Exception {
        KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
        gen.initialize(2048);
        KeyPair par = gen.generateKeyPair();
        X500Name nombre = new X500Name("CN=rumba-test, serialNumber=CUIT 20123456786");
        Instant ahora = Instant.now();
        var holder = new JcaX509v3CertificateBuilder(nombre, BigInteger.ONE, Date.from(ahora.minus(1, ChronoUnit.DAYS)),
                Date.from(ahora.plus(365, ChronoUnit.DAYS)), nombre, par.getPublic())
                .build(new JcaContentSignerBuilder("SHA256withRSA").build(par.getPrivate()));
        return new Credencial(pem(holder), pem(par.getPrivate()), par);
    }

    private static String pem(Object objeto) throws Exception {
        StringWriter out = new StringWriter();
        try (JcaPEMWriter writer = new JcaPEMWriter(out)) {
            writer.writeObject(objeto);
        }
        return out.toString();
    }

    static ArcaConfig config(String certificado, String clave) {
        return new ArcaConfig("homologacion", "20-12345678-6", 3, certificado, clave, "https://wsaa.test/LoginCms",
                "https://wsfe.test/service.asmx", "Rumba Habana SRL", "Av. Siempre Viva 123", "901-123456-7",
                "01/03/2026", new java.math.BigDecimal("10000000"));
    }
}
