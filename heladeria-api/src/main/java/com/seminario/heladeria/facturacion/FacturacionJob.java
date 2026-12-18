package com.seminario.heladeria.facturacion;

import com.seminario.heladeria.entity.ComprobanteEstado;
import com.seminario.heladeria.repository.ComprobanteRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;

/**
 * Every minute: queues the receipts whose next attempt is due (ARCA was down, an answer never
 * came, or ARCA was not configured yet). Only runs where jobs are enabled (not in tests).
 */
@Component
public class FacturacionJob {

    private final ComprobanteRepository repository;
    private final EmisorComprobantes emisor;
    private final ArcaConfig config;

    public FacturacionJob(ComprobanteRepository repository, EmisorComprobantes emisor, ArcaConfig config) {
        this.repository = repository;
        this.emisor = emisor;
        this.config = config;
    }

    @Scheduled(fixedDelayString = "${app.arca.job-ms:60000}", initialDelayString = "${app.arca.job-ms:60000}")
    public void reintentar() {
        if (!config.configurado()) return;
        repository.findIdsAEmitir(List.of(ComprobanteEstado.PENDIENTE, ComprobanteEstado.ENVIANDO), Instant.now())
                .forEach(emisor::encolar);
    }
}
