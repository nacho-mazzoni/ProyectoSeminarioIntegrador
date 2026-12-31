package com.seminario.heladeria.service;

import com.seminario.heladeria.dto.request.*;
import com.seminario.heladeria.dto.response.*;
import com.seminario.heladeria.entity.*;
import com.seminario.heladeria.repository.*;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;
import com.seminario.heladeria.exception.ResourceNotFoundException;
import com.seminario.heladeria.exception.BusinessRuleException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;

@Slf4j
@Service
public class ProductoService {

    private final ProductoRepository productoRepository;
    private final CategoriaRepository categoriaRepository;
    private final SaborRepository saborRepository;
    private final AdicionalRepository adicionalRepository;

    public ProductoService(ProductoRepository productoRepository,
                           CategoriaRepository categoriaRepository,
                           SaborRepository saborRepository,
                           AdicionalRepository adicionalRepository) {
        this.productoRepository = productoRepository;
        this.categoriaRepository = categoriaRepository;
        this.saborRepository = saborRepository;
        this.adicionalRepository = adicionalRepository;
    }

    @Transactional(readOnly = true)
    public List<ProductoResponse> findAllProductoResponses(String nombre, Long idCategoria,
                                                           BigDecimal precioMin, BigDecimal precioMax) {
        Specification<Producto> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (nombre != null && !nombre.isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("nombre")), "%" + nombre.toLowerCase() + "%"));
            }
            if (idCategoria != null) {
                predicates.add(cb.equal(root.get("categoria").get("idCategoria"), idCategoria));
            }
            if (precioMin != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("precioBase"), precioMin));
            }
            if (precioMax != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("precioBase"), precioMax));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        return productoRepository.findAll(spec).stream()
                .filter(p -> p.getActivo() && p.getStockEnvases() > 0)
                .map(ProductoResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ProductoResponse> findAllProductoAdminResponses() {
        return productoRepository.findAll().stream().map(ProductoResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public ProductoResponse findProductoResponseById(Long id) {
        Producto producto = productoRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Producto no encontrado"));
        if (!Boolean.TRUE.equals(producto.getActivo()) || producto.getStockEnvases() <= 0) {
            throw new ResourceNotFoundException("Producto no disponible");
        }
        return ProductoResponse.from(producto);
    }

    /**
     * Cuanto helado consume el producto por venta: por peso (potes) o por bocha (cucuruchos, vasitos).
     * Palitos y postres no cargan ninguno y solo usan stock_envases.
     */
    private void aplicarConsumoDeSabores(Producto producto, ProductoRequest request) {
        Integer porUnidad = request.getGramosPorUnidad();
        Integer porBocha = request.getGramosPorBocha();
        if (porUnidad != null && porBocha != null) {
            throw new BusinessRuleException("Cargá los gramos por unidad (pote) o por bocha, no ambos");
        }
        if (porUnidad != null && producto.getMaxSabores() == 0) {
            throw new BusinessRuleException("Un producto sin sabores no puede tener gramos por unidad");
        }
        if (porBocha != null && producto.getMaxBochas() == null) {
            throw new BusinessRuleException("Los gramos por bocha requieren definir el máximo de bochas");
        }
        if (porBocha == null && producto.getMaxBochas() != null) {
            throw new BusinessRuleException("Indicá cuántos gramos descuenta cada bocha");
        }
        producto.setGramosPorUnidad(porUnidad);
        producto.setGramosPorBocha(porBocha);
    }

    /** Only scoop products (cones and cups) charge per extra scoop; a tub costs the same with one flavor or many. */
    private void aplicarPrecioPorBocha(Producto producto, ProductoRequest request) {
        if (request.getPrecioPorBocha() != null && producto.getMaxBochas() == null) {
            throw new BusinessRuleException("Solo los cucuruchos y vasitos tienen precio por bocha extra");
        }
        producto.setPrecioPorBocha(request.getPrecioPorBocha());
    }

    /**
     * How much ice cream a product holds is fixed once loaded: changing it would silently change what each sale
     * takes from the flavor stock. A product that never had it loaded can still be completed. The request may omit
     * the stored values; it is filled in with them.
     */
    private void conservarConsumo(Producto producto, ProductoRequest request) {
        if (producto.getGramosPorUnidad() == null && producto.getGramosPorBocha() == null
                && producto.getMaxBochas() == null) {
            return;
        }
        if (cambia(request.getGramosPorUnidad(), producto.getGramosPorUnidad())
                || cambia(request.getGramosPorBocha(), producto.getGramosPorBocha())
                || cambia(request.getMaxBochas(), producto.getMaxBochas())) {
            throw new BusinessRuleException("El contenido del producto no se puede modificar");
        }
        request.setGramosPorUnidad(producto.getGramosPorUnidad());
        request.setGramosPorBocha(producto.getGramosPorBocha());
        request.setMaxBochas(producto.getMaxBochas());
    }

    private static boolean cambia(Integer pedido, Integer guardado) {
        return pedido != null && !pedido.equals(guardado);
    }

    @Transactional
    public ProductoResponse crearProducto(ProductoRequest request) {
        if (request.getStockEnvases() == null) {
            throw new BusinessRuleException("El stock es obligatorio");
        }
        Categoria categoria = categoriaRepository.findById(request.getIdCategoria())
                .orElseThrow(() -> new ResourceNotFoundException("Categoría no encontrada"));

        Producto producto = new Producto();
        producto.setNombre(request.getNombre());
        producto.setStockEnvases(request.getStockEnvases());
        producto.setPrecioBase(request.getPrecioBase());
        producto.setMaxSabores(request.getMaxSabores());
        producto.setMaxBochas(request.getMaxBochas());
        aplicarPrecioPorBocha(producto, request);
        aplicarConsumoDeSabores(producto, request);
        producto.setCategoria(categoria);

        if (producto.getMaxSabores() > 0 && !categoria.getRequiereSabores()) {
            throw new BusinessRuleException("La categoría no admite sabores");
        }
        if (producto.getMaxSabores() == 0 && categoria.getRequiereSabores()) {
            throw new BusinessRuleException("La categoría requiere un máximo de sabores mayor que cero");
        }

        if (request.getIdsSabor() != null && !request.getIdsSabor().isEmpty()) {
            List<Sabor> sabores = saborRepository.findAllById(request.getIdsSabor());
            producto.setSabores(new HashSet<>(sabores));
        }

        return ProductoResponse.from(productoRepository.save(producto));
    }

    /**
     * Changes the stock only if the person typed another number, and only if it is still the one they saw: a sale made
     * meanwhile is never overwritten. Runs before loading the product, which then reads the new value.
     */
    private void cambiarStock(Long id, ProductoRequest request) {
        Integer nuevo = request.getStockEnvases();
        Integer visto = request.getStockEnvasesAnterior();
        if (nuevo == null || nuevo.equals(visto)) {
            return;
        }
        if (visto == null) {
            throw new BusinessRuleException("Para cambiar el stock indicá también el que había (stockEnvasesAnterior)");
        }
        if (productoRepository.cambiarStock(id, visto, nuevo, Instant.now()) == 0) {
            int actual = productoRepository.findById(id)
                    .orElseThrow(() -> new ResourceNotFoundException("Producto no encontrado")).getStockEnvases();
            throw new BusinessRuleException("El stock cambió mientras editabas: había " + visto + " y ahora hay " + actual
                    + ". No se guardó nada: revisalo y volvé a guardar");
        }
    }

    @Transactional
    public ProductoResponse actualizarProducto(Long id, ProductoRequest request) {
        cambiarStock(id, request);
        Producto producto = productoRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Producto no encontrado"));
        Categoria categoria = categoriaRepository.findById(request.getIdCategoria())
                .orElseThrow(() -> new ResourceNotFoundException("Categoría no encontrada"));

        producto.setNombre(request.getNombre());
        producto.setPrecioBase(request.getPrecioBase());
        producto.setMaxSabores(request.getMaxSabores());
        conservarConsumo(producto, request);
        producto.setMaxBochas(request.getMaxBochas());
        aplicarPrecioPorBocha(producto, request);
        aplicarConsumoDeSabores(producto, request);
        producto.setCategoria(categoria);

        if (producto.getMaxSabores() > 0 && !categoria.getRequiereSabores()) {
            throw new BusinessRuleException("La categoría no admite sabores");
        }
        if (producto.getMaxSabores() == 0 && categoria.getRequiereSabores()) {
            throw new BusinessRuleException("La categoría requiere un máximo de sabores mayor que cero");
        }

        if (request.getIdsSabor() != null) {
            List<Sabor> sabores = saborRepository.findAllById(request.getIdsSabor());
            producto.setSabores(new HashSet<>(sabores));
        }

        return ProductoResponse.from(productoRepository.save(producto));
    }

    @Transactional
    public void eliminarProducto(Long id) {
        Producto producto = productoRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Producto no encontrado"));
        producto.setActivo(false);
        productoRepository.save(producto);
    }

    @Transactional
    public ProductoResponse cambiarDisponibilidad(Long id, boolean activo) {
        Producto producto = productoRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Producto no encontrado"));
        producto.setActivo(activo);
        return ProductoResponse.from(productoRepository.save(producto));
    }

    @Transactional(readOnly = true)
    public List<CategoriaResponse> findAllCategoriaResponses() {
        return categoriaRepository.findAll().stream()
                .map(CategoriaResponse::from)
                .toList();
    }

    @Transactional
    public CategoriaResponse crearCategoria(CategoriaRequest request) {
        Categoria categoria = new Categoria();
        categoria.setNombre(request.getNombre());
        categoria.setRequiereSabores(request.getRequiereSabores());
        return CategoriaResponse.from(categoriaRepository.save(categoria));
    }

    @Transactional
    public CategoriaResponse actualizarCategoria(Long id, CategoriaRequest request) {
        Categoria categoria = categoriaRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Categoría no encontrada"));
        categoria.setNombre(request.getNombre());
        categoria.setRequiereSabores(request.getRequiereSabores());
        return CategoriaResponse.from(categoriaRepository.save(categoria));
    }

    @Transactional
    public void eliminarCategoria(Long id) {
        categoriaRepository.deleteById(id);
    }

    @Transactional(readOnly = true)
    public List<SaborResponse> findSaborResponsesDisponibles() {
        return saborRepository.findByDisponibleTrue().stream()
                .map(SaborResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<SaborResponse> findSaboresMasPedidos(int limite) {
        return saborRepository.findMasPedidos(Math.max(1, Math.min(limite, 50))).stream()
                .map(SaborResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<SaborResponse> findAllSaborResponses() {
        return saborRepository.findAll().stream()
                .map(SaborResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<AdicionalResponse> findAdicionalResponsesDisponibles() {
        return adicionalRepository.findByDisponibleTrue().stream()
                .map(AdicionalResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<AdicionalResponse> findAllAdicionalResponses() {
        return adicionalRepository.findAll().stream()
                .map(AdicionalResponse::from)
                .toList();
    }

    @Transactional
    public AdicionalResponse crearAdicional(AdicionalRequest request) {
        Adicional adicional = new Adicional();
        adicional.setNombre(request.getNombre());
        adicional.setPrecioExtra(request.getPrecioExtra());
        adicional.setDisponible(request.getDisponible());
        return AdicionalResponse.from(adicionalRepository.save(adicional));
    }

    @Transactional
    public AdicionalResponse actualizarAdicional(Long id, AdicionalRequest request) {
        Adicional adicional = adicionalRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Adicional no encontrado"));
        adicional.setNombre(request.getNombre());
        adicional.setPrecioExtra(request.getPrecioExtra());
        adicional.setDisponible(request.getDisponible());
        return AdicionalResponse.from(adicionalRepository.save(adicional));
    }

    @Transactional
    public void eliminarAdicional(Long id) {
        Adicional adicional = adicionalRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Adicional no encontrado"));
        adicional.setDisponible(false);
        adicionalRepository.save(adicional);
    }
}
