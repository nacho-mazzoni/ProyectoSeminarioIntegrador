package com.seminario.heladeria.facturacion;

import com.seminario.heladeria.entity.ArcaTicketAcceso;
import com.seminario.heladeria.repository.ArcaTicketAccesoRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.w3c.dom.Document;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;

/**
 * ARCA's authentication service (WSAA): trades a signed access request for a ticket (token +
 * sign) valid about 12 hours. The ticket is cached in memory and in the database, because WSAA
 * refuses a new one while the previous is still valid. Token and sign are never logged.
 */
@Slf4j
@Component
public class WsaaClient {

    static final String SERVICIO = "wsfe";
    /** Ask for a new ticket this long before the current one expires. */
    private static final Duration MARGEN = Duration.ofMinutes(10);

    public record Credenciales(String token, String sign, Instant vence) {}

    private final ArcaConfig config;
    private final ArcaTicketAccesoRepository repository;
    private final Soap soap;
    private final Clock clock;
    private Credenciales cache;

    @Autowired
    public WsaaClient(ArcaConfig config, ArcaTicketAccesoRepository repository, RestClient.Builder builder) {
        this(config, repository, new Soap(builder), Clock.systemDefaultZone());
    }

    WsaaClient(ArcaConfig config, ArcaTicketAccesoRepository repository, Soap soap, Clock clock) {
        this.config = config;
        this.repository = repository;
        this.soap = soap;
        this.clock = clock;
    }

    /** A valid ticket: the cached one, the stored one or a new one. */
    public synchronized Credenciales credenciales() {
        Instant limite = clock.instant().plus(MARGEN);
        if (cache != null && cache.vence().isAfter(limite)) return cache;
        ArcaTicketAcceso guardado = repository.findById(new ArcaTicketAcceso.Clave(SERVICIO, config.getAmbiente())).orElse(null);
        if (guardado != null && guardado.getVence().isAfter(limite)) {
            cache = new Credenciales(guardado.getToken(), guardado.getSign(), guardado.getVence());
            return cache;
        }
        cache = pedirTicket();
        repository.save(new ArcaTicketAcceso(SERVICIO, config.getAmbiente(), cache.token(), cache.sign(), cache.vence()));
        log.info("ARCA: nuevo ticket de acceso ({}), vence {}", config.getAmbiente(), cache.vence());
        return cache;
    }

    /** Drops the ticket (ARCA said it is no longer valid): the next call asks for a new one. */
    public synchronized void invalidar() {
        cache = null;
        repository.deleteById(new ArcaTicketAcceso.Clave(SERVICIO, config.getAmbiente()));
    }

    private Credenciales pedirTicket() {
        String tra = loginTicketRequest(clock.instant());
        String cms = CmsFirmador.firmar(tra.getBytes(StandardCharsets.UTF_8),
                ArcaConfig.leerPem(config.getCertificado()), ArcaConfig.leerPem(config.getClavePrivada()));
        String envelope = """
                <soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/" \
                xmlns:wsaa="http://wsaa.view.sua.dvadac.desein.afip.gov">\
                <soapenv:Header/><soapenv:Body><wsaa:loginCms><wsaa:in0>%s</wsaa:in0></wsaa:loginCms>\
                </soapenv:Body></soapenv:Envelope>""".formatted(cms);
        Document respuesta = Soap.parsear(soap.llamar(config.getWsaaUrl(), "", envelope));
        String fault = Soap.fault(respuesta);
        if (fault != null) {
            // e.g. "El CEE ya posee un TA valido para el acceso al WSN solicitado"
            throw new ArcaException("ARCA rechazó el acceso: " + fault, false);
        }
        String ticketXml = Soap.texto(respuesta, "loginCmsReturn");
        if (ticketXml == null || ticketXml.isBlank()) {
            throw new ArcaException("ARCA no devolvió el ticket de acceso", false);
        }
        Document ticket = Soap.parsear(ticketXml);
        String token = Soap.texto(ticket, "token");
        String sign = Soap.texto(ticket, "sign");
        String vence = Soap.texto(ticket, "expirationTime");
        if (token == null || sign == null || vence == null) {
            throw new ArcaException("El ticket de acceso de ARCA vino incompleto", false);
        }
        return new Credenciales(token, sign, OffsetDateTime.parse(vence).toInstant());
    }

    /** The access request (TRA): valid from 10 minutes ago to 10 minutes ahead (clock skew). */
    static String loginTicketRequest(Instant ahora) {
        ZoneId zona = ZoneId.systemDefault();
        DateTimeFormatter iso = DateTimeFormatter.ISO_OFFSET_DATE_TIME;
        Instant base = ahora.truncatedTo(ChronoUnit.SECONDS);
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <loginTicketRequest version="1.0"><header><uniqueId>%d</uniqueId>\
                <generationTime>%s</generationTime><expirationTime>%s</expirationTime></header>\
                <service>%s</service></loginTicketRequest>""".formatted(
                base.getEpochSecond(),
                base.minus(Duration.ofMinutes(10)).atZone(zona).format(iso),
                base.plus(Duration.ofMinutes(10)).atZone(zona).format(iso),
                SERVICIO);
    }
}
