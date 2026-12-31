package com.seminario.heladeria.service;

import com.seminario.heladeria.dto.response.TurnoCajaResponse;
import com.seminario.heladeria.entity.GustosEstado;
import com.seminario.heladeria.entity.RetiroCaja;
import com.seminario.heladeria.entity.TurnoCaja;
import com.seminario.heladeria.entity.Usuario;
import com.seminario.heladeria.exception.BusinessRuleException;
import com.seminario.heladeria.exception.ResourceNotFoundException;
import com.seminario.heladeria.repository.DetallePedidoRepository;
import com.seminario.heladeria.repository.RetiroCajaRepository;
import com.seminario.heladeria.repository.TurnoCajaRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

/**
 * Cash shifts: open with the cash in the drawer, record withdrawals, close after counting. The online store opens and
 * closes with the shift.
 * <p>Expected cash = opening cash + approved cash sales of the shift - withdrawals. Cards and transfers are
 * reported apart (no count). All amounts come from the request: nothing is carried over from earlier shifts.</p>
 */
@Slf4j
@Service
public class TurnoCajaService {

    private final TurnoCajaRepository turnoRepository;
    private final RetiroCajaRepository retiroRepository;
    private final DetallePedidoRepository detallePedidoRepository;
    private final TiendaOnlineService tiendaOnline;
    private final JornadaService jornadaService;

    public TurnoCajaService(TurnoCajaRepository turnoRepository,
                            RetiroCajaRepository retiroRepository,
                            DetallePedidoRepository detallePedidoRepository,
                            TiendaOnlineService tiendaOnline,
                            JornadaService jornadaService) {
        this.turnoRepository = turnoRepository;
        this.retiroRepository = retiroRepository;
        this.detallePedidoRepository = detallePedidoRepository;
        this.tiendaOnline = tiendaOnline;
        this.jornadaService = jornadaService;
    }

    @Transactional
    public TurnoCajaResponse abrir(BigDecimal fondoInicial, Usuario usuario) {
        if (fondoInicial == null || fondoInicial.signum() < 0) {
            throw new BusinessRuleException("Ingresá el efectivo que hay en caja");
        }
        if (turnoRepository.findFirstByFechaCierreIsNull().isPresent()) {
            throw new BusinessRuleException("Ya hay un turno de caja abierto");
        }
        TurnoCaja turno = new TurnoCaja();
        turno.setUsuarioApertura(usuario);
        turno.setFechaApertura(Instant.now());
        turno.setFondoInicial(dinero(fondoInicial));
        try {
            turno = turnoRepository.saveAndFlush(turno);
        } catch (DataIntegrityViolationException e) {
            // Two people opened at the same time: the partial unique index lets only one through.
            throw new BusinessRuleException("Ya hay un turno de caja abierto");
        }
        tiendaOnline.cambiar(true, usuario);
        jornadaService.entradaSiFalta(usuario);
        log.info("Turno de caja {} abierto por {} con ${}", turno.getIdTurno(), usuario.getEmail(), turno.getFondoInicial());
        return armar(turno);
    }

    /** The open shift, if any. */
    @Transactional(readOnly = true)
    public Optional<TurnoCajaResponse> actual() {
        return turnoRepository.findFirstByFechaCierreIsNull().map(this::armar);
    }

    /**
     * Open shift for a sale, locked FOR SHARE until the sale commits. Fails when the cash register is closed.
     * Must be called inside the sale's transaction.
     */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public TurnoCaja turnoAbiertoParaVenta() {
        return turnoAbierto("Abrí la caja antes de registrar ventas");
    }

    /** Same, for any other income of the shift (a confirmed transfer), with its own message. */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public TurnoCaja turnoAbierto(String mensajeSiEstaCerrada) {
        return turnoRepository.findAbiertoCompartido()
                .orElseThrow(() -> new BusinessRuleException(mensajeSiEstaCerrada));
    }

    @Transactional
    public TurnoCajaResponse registrarRetiro(BigDecimal monto, String motivo, Usuario usuario) {
        if (monto == null || monto.signum() <= 0) {
            throw new BusinessRuleException("El monto a retirar debe ser mayor a cero");
        }
        if (motivo == null || motivo.isBlank()) {
            throw new BusinessRuleException("Indicá el motivo del retiro");
        }
        TurnoCaja turno = turnoAbiertoBloqueado();
        BigDecimal disponible = esperado(turno);
        if (dinero(monto).compareTo(disponible) > 0) {
            throw new BusinessRuleException("No hay tanto efectivo en caja: el disponible es $" + disponible.toPlainString());
        }
        RetiroCaja retiro = new RetiroCaja();
        retiro.setTurno(turno);
        retiro.setMonto(dinero(monto));
        retiro.setMotivo(motivo.trim());
        retiro.setUsuario(usuario);
        retiro.setFecha(Instant.now());
        retiroRepository.save(retiro);
        log.info("Retiro de ${} del turno {} por {}: {}", retiro.getMonto(), turno.getIdTurno(), usuario.getEmail(), retiro.getMotivo());
        return armar(turno);
    }

    @Transactional
    public TurnoCajaResponse cerrar(BigDecimal efectivoContado, String notas, Usuario usuario) {
        if (efectivoContado == null || efectivoContado.signum() < 0) {
            throw new BusinessRuleException("Ingresá el efectivo contado");
        }
        TurnoCaja turno = turnoAbiertoBloqueado();
        BigDecimal esperado = esperado(turno);
        BigDecimal contado = dinero(efectivoContado);
        BigDecimal diferencia = contado.subtract(esperado);
        String nota = notas == null ? null : notas.trim();
        if (diferencia.signum() != 0 && (nota == null || nota.isEmpty())) {
            throw new BusinessRuleException("El efectivo no cuadra (diferencia de $" + diferencia.toPlainString()
                    + "): explicá el motivo en las notas");
        }
        turno.setFechaCierre(Instant.now());
        turno.setUsuarioCierre(usuario);
        turno.setEfectivoEsperado(esperado);
        turno.setEfectivoContado(contado);
        turno.setDiferencia(diferencia);
        turno.setNotas(nota == null || nota.isEmpty() ? null : nota);
        turnoRepository.save(turno);
        tiendaOnline.cambiar(false, usuario);
        log.info("Turno de caja {} cerrado por {}: esperado ${}, contado ${}, diferencia ${}",
                turno.getIdTurno(), usuario.getEmail(), esperado, contado, diferencia);
        return armar(turno);
    }

    /** Shifts opened between two dates (inclusive), newest first. */
    @Transactional(readOnly = true)
    public List<TurnoCajaResponse> historial(LocalDate desde, LocalDate hasta) {
        ZoneId zona = ZoneId.systemDefault();
        LocalDate fin = hasta != null ? hasta : LocalDate.now();
        LocalDate inicio = desde != null ? desde : fin.minusDays(30);
        return turnoRepository.findEntre(inicio.atStartOfDay(zona).toInstant(), fin.plusDays(1).atStartOfDay(zona).toInstant())
                .stream().map(this::armar).toList();
    }

    @Transactional(readOnly = true)
    public TurnoCajaResponse detalle(Long idTurno) {
        return armar(turnoRepository.findById(idTurno)
                .orElseThrow(() -> new ResourceNotFoundException("Turno de caja no encontrado")));
    }

    private TurnoCaja turnoAbiertoBloqueado() {
        TurnoCaja abierto = turnoRepository.findFirstByFechaCierreIsNull()
                .orElseThrow(() -> new BusinessRuleException("No hay un turno de caja abierto"));
        // Locks the row FOR UPDATE (waits for sales in flight) and re-checks it is still open.
        TurnoCaja turno = turnoRepository.findForUpdate(abierto.getIdTurno())
                .orElseThrow(() -> new BusinessRuleException("No hay un turno de caja abierto"));
        if (!turno.estaAbierto()) {
            throw new BusinessRuleException("El turno de caja ya estaba cerrado");
        }
        return turno;
    }

    /** Opening cash + cash sales - withdrawals, live from the database. */
    private BigDecimal esperado(TurnoCaja turno) {
        return dinero(turno.getFondoInicial())
                .add(totales(turno.getIdTurno()).efectivo())
                .subtract(retiroRepository.totalRetiros(turno.getIdTurno()));
    }

    private record Totales(long cantidad, BigDecimal total, BigDecimal efectivo, BigDecimal debito,
                           BigDecimal credito, BigDecimal transferencia) {}

    private Totales totales(Long idTurno) {
        long cantidad = 0;
        BigDecimal total = BigDecimal.ZERO;
        BigDecimal efectivo = BigDecimal.ZERO, debito = BigDecimal.ZERO, credito = BigDecimal.ZERO, transferencia = BigDecimal.ZERO;
        for (Object[] fila : turnoRepository.totalesPorMetodo(idTurno)) {
            String metodo = (String) fila[0];
            long n = ((Number) fila[1]).longValue();
            BigDecimal monto = (BigDecimal) fila[2];
            cantidad += n;
            total = total.add(monto);
            switch (metodo) {
                case PagoService.EFECTIVO -> efectivo = efectivo.add(monto);
                case PagoService.DEBITO -> debito = debito.add(monto);
                case PagoService.CREDITO -> credito = credito.add(monto);
                case PagoService.TRANSFERENCIA -> transferencia = transferencia.add(monto);
                default -> { /* online methods never belong to a shift */ }
            }
        }
        return new Totales(cantidad, total, efectivo, debito, credito, transferencia);
    }

    private TurnoCajaResponse armar(TurnoCaja t) {
        Totales tot = totales(t.getIdTurno());
        List<RetiroCaja> retiros = retiroRepository.findByTurnoIdTurnoOrderByFechaAsc(t.getIdTurno());
        BigDecimal totalRetiros = retiros.stream().map(RetiroCaja::getMonto).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal esperado = t.estaAbierto()
                ? dinero(t.getFondoInicial()).add(tot.efectivo()).subtract(totalRetiros)
                : t.getEfectivoEsperado();
        return new TurnoCajaResponse(
                t.getIdTurno(), t.estaAbierto(),
                t.getUsuarioApertura().getEmail(), t.getFechaApertura(), t.getFondoInicial(),
                t.getUsuarioCierre() != null ? t.getUsuarioCierre().getEmail() : null, t.getFechaCierre(),
                tot.cantidad(), tot.total(), tot.efectivo(), tot.debito(), tot.credito(), tot.transferencia(),
                totalRetiros,
                retiros.stream().map(r -> new TurnoCajaResponse.Retiro(
                        r.getIdRetiro(), r.getMonto(), r.getMotivo(), r.getUsuario().getEmail(), r.getFecha())).toList(),
                esperado, t.getEfectivoContado(), t.getDiferencia(), t.getNotas(),
                detallePedidoRepository.countByGustosEstado(GustosEstado.PENDIENTE));
    }

    private static BigDecimal dinero(BigDecimal valor) {
        return valor.setScale(2, RoundingMode.HALF_UP);
    }
}
