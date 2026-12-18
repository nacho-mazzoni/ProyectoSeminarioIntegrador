package com.seminario.heladeria.facturacion;

import org.bouncycastle.asn1.pkcs.PrivateKeyInfo;
import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cert.jcajce.JcaCertStore;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cms.CMSProcessableByteArray;
import org.bouncycastle.cms.CMSSignedData;
import org.bouncycastle.cms.CMSSignedDataGenerator;
import org.bouncycastle.cms.jcajce.JcaSignerInfoGeneratorBuilder;
import org.bouncycastle.openssl.PEMKeyPair;
import org.bouncycastle.openssl.PEMParser;
import org.bouncycastle.openssl.jcajce.JcaPEMKeyConverter;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.bouncycastle.operator.jcajce.JcaDigestCalculatorProviderBuilder;

import java.io.StringReader;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;
import java.util.Base64;
import java.util.List;

/**
 * Signs the WSAA access request (TRA) as ARCA wants it: CMS SignedData with the content attached,
 * SHA-256 with RSA, signed with the shop's key and carrying its certificate. Base64 result.
 */
final class CmsFirmador {

    private CmsFirmador() {}

    static String firmar(byte[] contenido, String certificadoPem, String clavePem) {
        try {
            X509Certificate certificado = leerCertificado(certificadoPem);
            PrivateKey clave = leerClave(clavePem);
            ContentSigner firmante = new JcaContentSignerBuilder("SHA256withRSA").build(clave);
            CMSSignedDataGenerator generador = new CMSSignedDataGenerator();
            generador.addSignerInfoGenerator(new JcaSignerInfoGeneratorBuilder(
                    new JcaDigestCalculatorProviderBuilder().build()).build(firmante, certificado));
            generador.addCertificates(new JcaCertStore(List.of(certificado)));
            CMSSignedData firmado = generador.generate(new CMSProcessableByteArray(contenido), true);
            return Base64.getEncoder().encodeToString(firmado.getEncoded());
        } catch (ArcaException e) {
            throw e;
        } catch (Exception e) {
            // Never include key material in the message.
            throw new ArcaException("No se pudo firmar el pedido de acceso a ARCA (revisá el certificado y la clave)", false, e);
        }
    }

    static X509Certificate leerCertificado(String pem) throws Exception {
        try (PEMParser parser = new PEMParser(new StringReader(pem))) {
            Object objeto = parser.readObject();
            if (!(objeto instanceof X509CertificateHolder holder)) {
                throw new ArcaException("El certificado de ARCA no es un certificado PEM válido", false);
            }
            return new JcaX509CertificateConverter().getCertificate(holder);
        }
    }

    /** Accepts PKCS#8 ("BEGIN PRIVATE KEY") and PKCS#1 ("BEGIN RSA PRIVATE KEY") keys. */
    static PrivateKey leerClave(String pem) throws Exception {
        try (PEMParser parser = new PEMParser(new StringReader(pem))) {
            Object objeto = parser.readObject();
            JcaPEMKeyConverter conversor = new JcaPEMKeyConverter();
            if (objeto instanceof PEMKeyPair par) return conversor.getKeyPair(par).getPrivate();
            if (objeto instanceof PrivateKeyInfo info) return conversor.getPrivateKey(info);
            throw new ArcaException("La clave privada de ARCA no es una clave PEM sin contraseña", false);
        }
    }
}
