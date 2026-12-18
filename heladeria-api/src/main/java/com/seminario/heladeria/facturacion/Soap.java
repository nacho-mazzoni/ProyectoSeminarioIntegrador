package com.seminario.heladeria.facturacion;

import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.net.ConnectException;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Minimal SOAP 1.1 over {@link RestClient} for ARCA's services, plus namespace-agnostic DOM
 * helpers. XML is parsed with DTDs and external entities disabled.
 */
class Soap {

    private final RestClient rest;

    Soap(RestClient.Builder builder) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(10));
        factory.setReadTimeout(Duration.ofSeconds(40));
        this.rest = builder.requestFactory(factory).build();
    }

    /** For tests: a client already bound to a mock server. */
    Soap(RestClient rest) {
        this.rest = rest;
    }

    /**
     * Posts an envelope and returns the response body. A SOAP fault (HTTP 500 with a body) is
     * returned too, so the caller can read its faultstring. A connection that never opened is
     * certain (nothing reached ARCA); anything else after sending is uncertain.
     */
    String llamar(String url, String soapAction, String envelope) {
        try {
            return rest.post()
                    .uri(url)
                    .contentType(new MediaType("text", "xml", StandardCharsets.UTF_8))
                    .header("SOAPAction", "\"" + soapAction + "\"")
                    .body(envelope)
                    .retrieve()
                    .body(String.class);
        } catch (HttpStatusCodeException e) {
            String body = e.getResponseBodyAsString();
            if (body.contains("Fault")) return body;
            throw new ArcaException("ARCA respondió HTTP " + e.getStatusCode().value(), true, e);
        } catch (ResourceAccessException e) {
            boolean noConecto = e.getCause() instanceof ConnectException || e.getCause() instanceof UnknownHostException;
            throw new ArcaException(noConecto ? "No se pudo conectar con ARCA" : "ARCA no respondió a tiempo", !noConecto, e);
        } catch (RuntimeException e) {
            throw new ArcaException("Error de comunicación con ARCA", true, e);
        }
    }

    static Document parsear(String xml) {
        try {
            DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
            f.setNamespaceAware(true);
            f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            f.setFeature("http://xml.org/sax/features/external-general-entities", false);
            f.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            f.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            f.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            f.setXIncludeAware(false);
            f.setExpandEntityReferences(false);
            return f.newDocumentBuilder().parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new ArcaException("Respuesta de ARCA ilegible", true, e);
        }
    }

    /** First element with that local name under {@code raiz} (any namespace), or null. */
    static Element elemento(Node raiz, String nombre) {
        NodeList nodos = raiz instanceof Document d
                ? d.getElementsByTagNameNS("*", nombre)
                : ((Element) raiz).getElementsByTagNameNS("*", nombre);
        return nodos.getLength() == 0 ? null : (Element) nodos.item(0);
    }

    static List<Element> elementos(Node raiz, String nombre) {
        NodeList nodos = raiz instanceof Document d
                ? d.getElementsByTagNameNS("*", nombre)
                : ((Element) raiz).getElementsByTagNameNS("*", nombre);
        List<Element> lista = new ArrayList<>();
        for (int i = 0; i < nodos.getLength(); i++) lista.add((Element) nodos.item(i));
        return lista;
    }

    /** Trimmed text of the first element with that name, or null. */
    static String texto(Node raiz, String nombre) {
        Element e = elemento(raiz, nombre);
        return e == null ? null : e.getTextContent().trim();
    }

    /** The faultstring of a SOAP fault, or null. */
    static String fault(Document doc) {
        return texto(doc, "faultstring");
    }

    static String escapar(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
