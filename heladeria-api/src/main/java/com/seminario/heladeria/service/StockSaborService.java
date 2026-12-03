package com.seminario.heladeria.service;

import com.seminario.heladeria.dto.request.AjusteStockRequest;
import com.seminario.heladeria.dto.request.ProduccionRequest;
import com.seminario.heladeria.dto.response.MovimientoStockResponse;
import com.seminario.heladeria.dto.response.PaginaResponse;
import com.seminario.heladeria.dto.response.SaborResponse;
import com.seminario.heladeria.entity.Sabor;
import com.seminario.heladeria.entity.TipoMovimiento;
import com.seminario.heladeria.entity.Usuario;
import com.seminario.heladeria.exception.BusinessRuleException;
import com.seminario.heladeria.exception.ResourceNotFoundException;
import com.seminario.heladeria.repository.MovimientoStockRepository;
import com.seminario.heladeria.repository.SaborRepository;
import jakarta.persistence.EntityManager;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

/** Operaciones manuales del administrador sobre el stock de un sabor: producción, ajustes y mermas. */
@Service
public class StockSaborService {

    private static final int TAMANIO_MAX_PAGINA = 100;

    private final SaborRepository saborRepository;
    private final MovimientoStockRepository movimientoRepository;
    private final StockService stockService;
    private final EntityManager entityManager;

    public StockSaborService(SaborRepository saborRepository,
                             MovimientoStockRepository movimientoRepository,
                             StockService stockService,
                             EntityManager entityManager) {
        this.saborRepository = saborRepository;
        this.movimientoRepository = movimientoRepository;
        this.stockService = stockService;
        this.entityManager = entityManager;
    }

    /** Suma baldes producidos; si el sabor estaba agotado por el sistema, vuelve a estar disponible. */
    @Transactional
    public SaborResponse cargarProduccion(Long idSabor, ProduccionRequest request, Usuario usuario) {
        Sabor sabor = buscar(idSabor);
        int gramos = request.baldes()
                .multiply(BigDecimal.valueOf(sabor.getGramosPorBalde()))
                .setScale(0, RoundingMode.HALF_UP)
                .intValueExact();
        if (gramos <= 0) {
            throw new BusinessRuleException("La cantidad es demasiado chica");
        }
        saborRepository.sumarGramos(idSabor, gramos, Instant.now());
        stockService.registrar(TipoMovimiento.PRODUCCION, idSabor, null, gramos, null, usuario, textoOpcional(request.motivo()));
        return recargar(idSabor);
    }

    /** Ajuste (con signo) o merma (siempre resta) con motivo obligatorio. Nunca deja el stock bajo 0. */
    @Transactional
    public SaborResponse registrarAjuste(Long idSabor, AjusteStockRequest request, Usuario usuario) {
        TipoMovimiento tipo = request.tipo();
        if (tipo != TipoMovimiento.AJUSTE && tipo != TipoMovimiento.MERMA) {
            throw new BusinessRuleException("El tipo debe ser AJUSTE o MERMA");
        }
        if (request.motivo() == null || request.motivo().isBlank()) {
            throw new BusinessRuleException("El motivo es obligatorio");
        }
        int gramos = request.gramos();
        if (gramos == 0 || (tipo == TipoMovimiento.MERMA && gramos < 0)) {
            throw new BusinessRuleException(tipo == TipoMovimiento.MERMA
                    ? "La merma debe ser una cantidad positiva"
                    : "El ajuste no puede ser cero");
        }
        Sabor sabor = buscar(idSabor);
        int delta = tipo == TipoMovimiento.MERMA ? -gramos : gramos;
        Instant ahora = Instant.now();
        if (delta > 0) {
            saborRepository.sumarGramos(idSabor, delta, ahora);
        } else if (saborRepository.restarGramos(idSabor, -delta, ahora) == 0) {
            throw new BusinessRuleException("No hay stock suficiente en " + sabor.getNombre()
                    + " para descontar esa cantidad");
        }
        stockService.registrar(tipo, idSabor, null, delta, null, usuario, request.motivo().trim());
        return recargar(idSabor);
    }

    @Transactional(readOnly = true)
    public PaginaResponse<MovimientoStockResponse> historial(Long idSabor, int pagina, int tamanio) {
        buscar(idSabor);
        int size = Math.min(Math.max(tamanio, 1), TAMANIO_MAX_PAGINA);
        return PaginaResponse.de(
                movimientoRepository.findHistorialSabor(idSabor, PageRequest.of(Math.max(pagina, 0), size)),
                MovimientoStockResponse::from);
    }

    private Sabor buscar(Long idSabor) {
        return saborRepository.findById(idSabor)
                .orElseThrow(() -> new ResourceNotFoundException("Sabor no encontrado"));
    }

    /** Los UPDATE masivos no actualizan la entidad cargada: se vuelve a leer para responder el stock real. */
    private SaborResponse recargar(Long idSabor) {
        Sabor sabor = buscar(idSabor);
        entityManager.refresh(sabor);
        return SaborResponse.from(sabor);
    }

    private static String textoOpcional(String texto) {
        return texto == null || texto.isBlank() ? null : texto.trim();
    }
}
