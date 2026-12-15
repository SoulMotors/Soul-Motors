package com.soulmotors.api.inventario.service;

import java.util.ArrayList;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.soulmotors.api.common.BusinessException;
import com.soulmotors.api.common.ConflictException;
import com.soulmotors.api.common.NotFoundException;
import com.soulmotors.api.inventario.dto.EntradaStockRequest;
import com.soulmotors.api.inventario.dto.MovimientoResponse;
import com.soulmotors.api.inventario.dto.PiezaRequest;
import com.soulmotors.api.inventario.dto.PiezaResponse;
import com.soulmotors.api.inventario.dto.PiezaTallerResponse;
import com.soulmotors.api.inventario.model.MovInventario;
import com.soulmotors.api.inventario.model.Pieza;
import com.soulmotors.api.inventario.model.TipoMovimiento;
import com.soulmotors.api.inventario.model.TipoPieza;
import com.soulmotors.api.inventario.repository.MovInventarioRepository;
import com.soulmotors.api.inventario.repository.PiezaRepository;
import com.soulmotors.api.usuario.Usuario;
import com.soulmotors.api.usuario.UsuarioRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class PiezaService {

    private final PiezaRepository piezaRepo;
    private final MovInventarioRepository movRepo;
    private final UsuarioRepository usuarioRepository;

    @PersistenceContext
    private EntityManager entityManager;

    @Transactional
    public PiezaResponse crear(PiezaRequest r) {
        registrarActorActualEnSesionBd();
        String skuLimpio = r.sku().trim();
        if (piezaRepo.existsBySkuIgnoreCase(skuLimpio)) {
            throw new ConflictException("Ya existe una pieza con el SKU " + skuLimpio);
        }
        int inicial = r.stockInicial() == null ? 0 : r.stockInicial();
        if (inicial < 0) {
            throw new BusinessException("El stock inicial no puede ser negativo");
        }

        Pieza p = new Pieza();
        p.setSku(skuLimpio);
        p.setNombre(r.nombre().trim());
        p.setCategoria(r.categoria());
        p.setSistema(normalizarTexto(r.sistema()));
        p.setImagenUrl(normalizarTexto(r.imagenUrl()));
        p.setPrecioVenta(r.precioVenta());
        p.setStockMinimo(r.stockMinimo());
        p.setStockMaximo(r.stockMaximo() != null ? r.stockMaximo() : 50);
        p.setStockActual(inicial);
        p = piezaRepo.save(p);

        if (inicial > 0) {
            guardarMovimiento(p, TipoMovimiento.Entrada, inicial);
        }
        return toResponse(p);
    }

    @Transactional(readOnly = true)
    public Page<PiezaResponse> listar(String q, TipoPieza tipo, String sistema, boolean bajoMinimo, boolean soloDisponibles, Pageable pageable) {
        Specification<Pieza> spec = construirSpec(q, tipo, sistema, bajoMinimo, soloDisponibles);
        return piezaRepo.findAll(spec, pageable).map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public Page<PiezaTallerResponse> listarConsultaTaller(String q, TipoPieza tipo, String sistema, Pageable pageable) {
        Specification<Pieza> spec = construirSpec(q, tipo, sistema, false, false);
        Pageable ordenNombre = pageable.getSort().isSorted()
                ? pageable
                : PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), Sort.by("nombre").ascending());
        return piezaRepo.findAll(spec, ordenNombre).map(this::toTallerResponse);
    }

    private Specification<Pieza> construirSpec(String q, TipoPieza tipo, String sistema, boolean bajoMinimo, boolean soloDisponibles) {
        return (root, cq, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            if (q != null && !q.isBlank()) {
                String like = "%" + q.trim().toLowerCase() + "%";
                ps.add(cb.or(
                        cb.like(cb.lower(root.get("nombre")), like),
                        cb.like(cb.lower(root.get("sku")), like),
                        cb.like(cb.lower(cb.coalesce(root.get("sistema"), "")), like)));
            }
            if (tipo != null) {
                ps.add(cb.equal(root.get("categoria"), tipo));
            }
            if (sistema != null && !sistema.isBlank()) {
                ps.add(cb.equal(cb.upper(root.get("sistema")), sistema.trim().toUpperCase()));
            }
            if (bajoMinimo) {
                ps.add(cb.lessThanOrEqualTo(root.get("stockActual"), root.get("stockMinimo")));
            }
            if (soloDisponibles) {
                ps.add(cb.greaterThan(root.get("stockActual"), 0));
            }
            return cb.and(ps.toArray(new Predicate[0]));
        };
    }

    @Transactional(readOnly = true)
    public PiezaResponse obtener(Long id) {
        return toResponse(buscar(id));
    }

    @Transactional
    public PiezaResponse actualizar(Long id, PiezaRequest r) {
        registrarActorActualEnSesionBd();
        Pieza p = buscar(id);
        String skuLimpio = r.sku().trim();
        if (piezaRepo.existsBySkuIgnoreCaseAndIdNot(skuLimpio, id)) {
            throw new ConflictException("Ya existe otra pieza con el SKU " + skuLimpio);
        }
        p.setSku(skuLimpio);
        p.setNombre(r.nombre().trim());
        p.setCategoria(r.categoria());
        p.setSistema(normalizarTexto(r.sistema()));
        p.setImagenUrl(normalizarTexto(r.imagenUrl()));
        p.setPrecioVenta(r.precioVenta());
        p.setStockMinimo(r.stockMinimo());
        if (r.stockMaximo() != null) {
            p.setStockMaximo(r.stockMaximo());
        }
        return toResponse(piezaRepo.save(p));
    }

    @Transactional
    public void desactivar(Long id) {
        registrarActorActualEnSesionBd();
        Pieza p = buscar(id);
        piezaRepo.delete(p);
    }

    @Transactional
    public PiezaResponse registrarEntrada(Long id, EntradaStockRequest r) {
        registrarActorActualEnSesionBd();
        if (r.cantidad() == null || r.cantidad() <= 0) {
            throw new BusinessException("La cantidad debe ser mayor a 0");
        }
        Pieza p = piezaRepo.findByIdForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Pieza " + id + " no existe"));

        int nuevo = p.getStockActual() + r.cantidad();
        p.setStockActual(nuevo);
        piezaRepo.save(p);

        guardarMovimiento(p, TipoMovimiento.Entrada, r.cantidad());
        return toResponse(p);
    }

    @Transactional
    public PiezaResponse registrarSalida(Long id, EntradaStockRequest r) {
        registrarActorActualEnSesionBd();
        if (r.cantidad() == null || r.cantidad() <= 0) {
            throw new BusinessException("La cantidad debe ser mayor a 0");
        }
        Pieza p = piezaRepo.findByIdForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Pieza " + id + " no existe"));

        int actual = p.getStockActual() != null ? p.getStockActual() : 0;
        if (actual < r.cantidad()) {
            throw new BusinessException("Stock insuficiente para disminuir " + r.cantidad()
                    + " unidad(es). Disponible: " + actual);
        }

        p.setStockActual(actual - r.cantidad());
        piezaRepo.save(p);

        guardarMovimiento(p, TipoMovimiento.Salida, r.cantidad());
        return toResponse(p);
    }

    @Transactional(readOnly = true)
    public Page<MovimientoResponse> movimientos(Long piezaId, Pageable pageable) {
        buscar(piezaId);
        return movRepo.findByPieza_IdOrderByIdDesc(piezaId, pageable)
                .map(m -> new MovimientoResponse(
                        m.getId(),
                        m.getPieza().getId(),
                        m.getTipoMovimiento(),
                        m.getCantidad(),
                        m.getCreadoAt()));
    }

    private void registrarActorActualEnSesionBd() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) {
            return;
        }
        if (!auth.isAuthenticated()
                || auth.getName() == null || auth.getName().isBlank()
                || "anonymousUser".equalsIgnoreCase(auth.getName())) {
            throw new AccessDeniedException("Usuario no autenticado.");
        }
        Usuario actual = usuarioRepository.findByCorreoOrUsername(auth.getName())
                .orElseThrow(() -> new AccessDeniedException(
                        "No se pudo verificar la identidad del usuario autenticado."));
        if (actual.getId() == null) {
            throw new AccessDeniedException("No se pudo verificar la identidad del usuario autenticado.");
        }
        if (entityManager != null) {
            var q = entityManager.createNativeQuery("SELECT set_config('app.current_user_id', :uid, true)");
            if (q != null) {
                q.setParameter("uid", actual.getId().toString()).getSingleResult();
            }
        }
    }

    private Pieza buscar(Long id) {
        return piezaRepo.findById(id)
                .orElseThrow(() -> new NotFoundException("Pieza " + id + " no existe"));
    }

    private void guardarMovimiento(Pieza pieza, TipoMovimiento tipo, int cantidad) {
        MovInventario m = new MovInventario();
        m.setPieza(pieza);
        m.setTipoMovimiento(tipo);
        m.setCantidad(cantidad);
        movRepo.save(m);
    }

    private String normalizarTexto(String valor) {
        return (valor == null || valor.isBlank()) ? null : valor.trim();
    }

    private PiezaResponse toResponse(Pieza p) {
        return new PiezaResponse(
                p.getId(),
                p.getSku(),
                p.getNombre(),
                p.getCategoria(),
                p.getSistema(),
                p.getImagenUrl(),
                p.getPrecioVenta(),
                p.getStockActual(),
                p.getStockMinimo(),
                p.getStockMaximo(),
                p.getStockActual() <= p.getStockMinimo());
    }

    private PiezaTallerResponse toTallerResponse(Pieza p) {
        return new PiezaTallerResponse(
                p.getId(),
                p.getSku(),
                p.getNombre(),
                p.getCategoria(),
                p.getSistema(),
                p.getImagenUrl(),
                p.getStockActual(),
                p.getStockMinimo(),
                p.getStockMaximo(),
                p.getStockActual() <= p.getStockMinimo());
    }
}
