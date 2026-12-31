package com.seminario.heladeria.service;

import com.seminario.heladeria.dto.request.JornadaRequest;
import com.seminario.heladeria.dto.response.JornadaResponse;
import com.seminario.heladeria.entity.Jornada;
import com.seminario.heladeria.entity.Usuario;
import com.seminario.heladeria.exception.BusinessRuleException;
import com.seminario.heladeria.exception.ResourceNotFoundException;
import com.seminario.heladeria.repository.JornadaRepository;
import com.seminario.heladeria.repository.UsuarioRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Staff time clock: each person clocks in and out with the server's time (never one typed by them).
 * Only an administrator corrects a period or loads a missing one, always with a reason, and the times the
 * person clocked are kept. Hours count on the day the period started (Buenos Aires time).
 */
@Slf4j
@Service
public class JornadaService {

    private static final Set<String> ROLES_PERSONAL = Set.of("CAJERO", "ADMINISTRADOR");
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");

    private final JornadaRepository jornadaRepository;
    private final UsuarioRepository usuarioRepository;
    private final Duration limiteRevision;
    private Clock clock = Clock.systemDefaultZone();

    public JornadaService(JornadaRepository jornadaRepository,
                          UsuarioRepository usuarioRepository,
                          @Value("${app.jornadas.horas-revision:14}") long horasRevision) {
        this.jornadaRepository = jornadaRepository;
        this.usuarioRepository = usuarioRepository;
        this.limiteRevision = Duration.ofHours(horasRevision);
    }

    /** Tests move the clock. */
    void setClock(Clock clock) {
        this.clock = clock;
    }

    // ---------------------------------------------------------------------
    // The person's own clock
    // ---------------------------------------------------------------------

    @Transactional(readOnly = true)
    public Optional<JornadaResponse> actual(Usuario usuario) {
        return jornadaRepository.findFirstByUsuarioIdUsuarioAndSalidaIsNull(usuario.getIdUsuario()).map(this::armar);
    }

    @Transactional
    public JornadaResponse entrada(Usuario usuario) {
        exigirPersonal(usuario);
        Optional<Jornada> abierta = jornadaRepository.findFirstByUsuarioIdUsuarioAndSalidaIsNull(usuario.getIdUsuario());
        if (abierta.isPresent()) {
            throw new BusinessRuleException("Ya empezaste tu turno a las " + hora(abierta.get().getEntrada()));
        }
        Jornada jornada = new Jornada();
        jornada.setUsuario(usuario);
        jornada.setEntrada(ahora());
        try {
            jornada = jornadaRepository.saveAndFlush(jornada);
        } catch (DataIntegrityViolationException e) {
            // Two clicks at once: the unique index lets only one in.
            throw new BusinessRuleException("Ya empezaste tu turno");
        }
        log.info("Entrada de {} a las {}", usuario.getEmail(), jornada.getEntrada());
        return armar(jornada);
    }

    @Transactional
    public JornadaResponse salida(Usuario usuario) {
        Jornada abierta = jornadaRepository.findFirstByUsuarioIdUsuarioAndSalidaIsNull(usuario.getIdUsuario())
                .orElseThrow(() -> new BusinessRuleException("No tenés un turno empezado"));
        Instant ahora = ahora();
        if (jornadaRepository.cerrarAbierta(usuario.getIdUsuario(), ahora) == 0) {
            throw new BusinessRuleException("No tenés un turno empezado");
        }
        Jornada cerrada = jornadaRepository.findById(abierta.getIdJornada()).orElseThrow();
        log.info("Salida de {} a las {} ({} min)", usuario.getEmail(), ahora, cerrada.duracion(ahora).toMinutes());
        return armar(cerrada);
    }

    /** Opening the till clocks the person in; whoever was already in keeps their time. */
    @Transactional
    public void entradaSiFalta(Usuario usuario) {
        exigirPersonal(usuario);
        if (jornadaRepository.abrirSiFalta(usuario.getIdUsuario(), ahora()) > 0) {
            log.info("Entrada de {} al abrir la caja", usuario.getEmail());
        }
    }

    /** Logging out clocks the person out; empty when they were not in. */
    @Transactional
    public Optional<JornadaResponse> salidaSiHay(Usuario usuario) {
        return actual(usuario).map(abierta -> salida(usuario));
    }

    /** The person's own periods (to see their hours). */
    @Transactional(readOnly = true)
    public List<JornadaResponse> mias(Usuario usuario, LocalDate desde, LocalDate hasta) {
        return listar(desde, hasta, usuario.getIdUsuario());
    }

    // ---------------------------------------------------------------------
    // Administration
    // ---------------------------------------------------------------------

    /** Periods that started between two dates (inclusive, Buenos Aires time), newest first. */
    @Transactional(readOnly = true)
    public List<JornadaResponse> listar(LocalDate desde, LocalDate hasta, Long idUsuario) {
        ZoneId zona = clock.getZone();
        LocalDate fin = hasta != null ? hasta : LocalDate.now(clock);
        LocalDate inicio = desde != null ? desde : fin.minusDays(30);
        if (inicio.isAfter(fin)) {
            throw new BusinessRuleException("La fecha desde no puede ser posterior a la fecha hasta");
        }
        if (inicio.plusDays(400).isBefore(fin)) {
            throw new BusinessRuleException("Elegí un período de hasta un año");
        }
        return jornadaRepository.findEntre(inicio.atStartOfDay(zona).toInstant(),
                        fin.plusDays(1).atStartOfDay(zona).toInstant(), idUsuario)
                .stream().map(this::armar).toList();
    }

    /** Corrects a period (forgotten clock-out, wrong time). Keeps the clocked times. */
    @Transactional
    public JornadaResponse corregir(Long idJornada, JornadaRequest request, Usuario admin) {
        Jornada jornada = jornadaRepository.findById(idJornada)
                .orElseThrow(() -> new ResourceNotFoundException("Jornada no encontrada"));
        validar(jornada.getUsuario().getIdUsuario(), idJornada, request);
        jornada.corregir(request.entrada(), request.salida(), request.motivo().trim(), admin, ahora());
        try {
            jornada = jornadaRepository.saveAndFlush(jornada);
        } catch (DataIntegrityViolationException e) {
            throw new BusinessRuleException("Esa persona ya tiene otra jornada abierta");
        }
        log.info("Jornada {} de {} corregida por {}: {}", idJornada, jornada.getUsuario().getEmail(), admin.getEmail(),
                request.motivo().trim());
        return armar(jornada);
    }

    /** Loads a period the person did not clock (e.g. forgot to come in through the system). */
    @Transactional
    public JornadaResponse cargar(JornadaRequest request, Usuario admin) {
        if (request.idUsuario() == null) {
            throw new BusinessRuleException("Elegí a la persona");
        }
        Usuario usuario = usuarioRepository.findById(request.idUsuario())
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado"));
        exigirPersonal(usuario);
        if (request.salida() == null) {
            throw new BusinessRuleException("Una jornada cargada a mano necesita la hora de salida");
        }
        validar(usuario.getIdUsuario(), -1L, request);
        Jornada jornada = new Jornada();
        jornada.setUsuario(usuario);
        jornada.setManual(true);
        jornada.corregir(request.entrada(), request.salida(), request.motivo().trim(), admin, ahora());
        jornada = jornadaRepository.saveAndFlush(jornada);
        log.info("Jornada {} de {} cargada a mano por {}: {}", jornada.getIdJornada(), usuario.getEmail(),
                admin.getEmail(), request.motivo().trim());
        return armar(jornada);
    }

    private void validar(Long idUsuario, Long excluir, JornadaRequest r) {
        Instant ahora = ahora();
        if (r.motivo() == null || r.motivo().isBlank()) {
            throw new BusinessRuleException("El motivo es obligatorio");
        }
        if (r.entrada().isAfter(ahora)) {
            throw new BusinessRuleException("La entrada no puede ser en el futuro");
        }
        if (r.salida() != null) {
            if (!r.salida().isAfter(r.entrada())) {
                throw new BusinessRuleException("La salida tiene que ser posterior a la entrada");
            }
            if (r.salida().isAfter(ahora)) {
                throw new BusinessRuleException("La salida no puede ser en el futuro");
            }
            if (Duration.between(r.entrada(), r.salida()).toHours() >= 24) {
                throw new BusinessRuleException("Una jornada no puede durar 24 horas o más");
            }
        }
        if (jornadaRepository.contarSuperpuestas(idUsuario, excluir, r.entrada(), r.salida()) > 0) {
            throw new BusinessRuleException("Se superpone con otra jornada de la misma persona");
        }
    }

    private static void exigirPersonal(Usuario usuario) {
        String rol = usuario.getRol() != null ? usuario.getRol().getNombreRol() : null;
        if (rol == null || !ROLES_PERSONAL.contains(rol.trim().toUpperCase(java.util.Locale.ROOT))) {
            throw new BusinessRuleException("Solo el personal ficha entrada y salida");
        }
    }

    private JornadaResponse armar(Jornada j) {
        return JornadaResponse.from(j, ahora(), limiteRevision);
    }

    private Instant ahora() {
        return clock.instant();
    }

    private String hora(Instant instante) {
        return HORA.format(instante.atZone(clock.getZone()));
    }
}
