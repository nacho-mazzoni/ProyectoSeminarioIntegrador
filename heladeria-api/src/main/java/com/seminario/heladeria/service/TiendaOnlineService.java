package com.seminario.heladeria.service;

import com.seminario.heladeria.dto.response.TiendaOnlineResponse;
import com.seminario.heladeria.entity.TiendaOnlineCambio;
import com.seminario.heladeria.entity.Usuario;
import com.seminario.heladeria.exception.BusinessRuleException;
import com.seminario.heladeria.repository.TiendaOnlineCambioRepository;
import com.seminario.heladeria.repository.TurnoCajaRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * Whether the web takes new orders. It opens and closes with the till ({@link TurnoCajaService}); during a shift the
 * staff can also pause it by hand, but it never opens with the till closed. Closed only stops new web orders: the
 * ones already created (payments, preparation, delivery) go on.
 */
@Slf4j
@Service
public class TiendaOnlineService {

    static final String MENSAJE_CERRADA = "La heladería está cerrada en este momento: no estamos tomando pedidos online";

    private final TiendaOnlineCambioRepository repository;
    private final TurnoCajaRepository turnoRepository;

    public TiendaOnlineService(TiendaOnlineCambioRepository repository, TurnoCajaRepository turnoRepository) {
        this.repository = repository;
        this.turnoRepository = turnoRepository;
    }

    @Transactional(readOnly = true)
    public TiendaOnlineResponse estado() {
        return repository.findFirstByOrderByIdCambioDesc()
                .map(c -> new TiendaOnlineResponse(c.isAbierta(), c.getFecha()))
                .orElseGet(() -> new TiendaOnlineResponse(false, null));
    }

    /** Setting the state it already has changes nothing (two people pressing it at once). */
    @Transactional
    public TiendaOnlineResponse cambiar(boolean abierta, Usuario operador) {
        // FOR SHARE: waits for a till being closed right now, so the store cannot stay open without one.
        if (abierta && turnoRepository.findAbiertoCompartido().isEmpty()) {
            throw new BusinessRuleException("Abrí la caja: la tienda online se abre con ella");
        }
        TiendaOnlineResponse actual = estado();
        if (actual.abierta() == abierta) {
            return actual;
        }
        TiendaOnlineCambio cambio = repository.save(new TiendaOnlineCambio(abierta, operador, Instant.now()));
        log.info("Tienda online {} por {}", abierta ? "abierta" : "cerrada", operador.getEmail());
        return new TiendaOnlineResponse(abierta, cambio.getFecha());
    }

    public void exigirAbierta() {
        if (!estado().abierta()) {
            throw new BusinessRuleException(MENSAJE_CERRADA);
        }
    }
}
