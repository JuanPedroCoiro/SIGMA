package com.ciemsa.sigma.reclamos.application;

import com.ciemsa.sigma.activos.Instalacion;
import com.ciemsa.sigma.ot.domain.CategoriaFalla;
import com.ciemsa.sigma.ot.domain.Incidente;
import com.ciemsa.sigma.reclamos.application.ReclamoDetalle.CategoriaPropuesta;
import com.ciemsa.sigma.reclamos.application.ReclamoDetalle.IncidenteGenerado;
import com.ciemsa.sigma.reclamos.application.ReclamoDetalle.InstalacionReclamo;
import com.ciemsa.sigma.reclamos.application.ReclamoDetalle.Mensaje;
import com.ciemsa.sigma.reclamos.application.ReclamoDetalle.Propuesta;
import com.ciemsa.sigma.reclamos.domain.EstadoReclamo;
import com.ciemsa.sigma.reclamos.domain.FotoReclamo;
import com.ciemsa.sigma.reclamos.domain.Reclamo;
import com.ciemsa.sigma.reclamos.infrastructure.FotoReclamoRepository;
import com.ciemsa.sigma.reclamos.infrastructure.MensajeReclamoRepository;
import com.ciemsa.sigma.reclamos.infrastructure.ReclamoRepository;
import com.ciemsa.sigma.shared.archivos.AlmacenArchivos;
import com.ciemsa.sigma.shared.domain.NoEncontradoException;
import jakarta.persistence.EntityManager;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Bandeja «Reclamos por revisar» (HU-23, CU-23 paso 10): solo consultas. La instalación y la
 * categoría son de otros módulos: se leen con joins, nunca se modifican desde acá.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class BandejaReclamosService {

  private static final String FILTRO = "where r.estado = :estado";
  private static final String CONSULTA =
      """
    select new com.ciemsa.sigma.reclamos.application.ReclamoPorRevisar(
        r.id, r.numero, r.canal, r.confirmadoEn, r.descripcion,
        ins.codigo, ins.nombre, r.direccion, cat.nombre,
        (select count(f) from FotoReclamo f where f.idReclamo = r.id))
    from Reclamo r
        left join Instalacion ins on ins.id = r.idInstalacion
        left join CategoriaFalla cat on cat.id = r.idCategoriaFallaPropuesta
    """
          + FILTRO
          + "\norder by r.confirmadoEn, r.id";

  private final EntityManager entityManager;
  private final ReclamoRepository reclamos;
  private final MensajeReclamoRepository mensajes;
  private final FotoReclamoRepository fotos;
  private final AlmacenArchivos almacenArchivos;

  /**
   * Los reclamos en ese estado, del que espera hace más tiempo al más nuevo (por la fecha en que la
   * persona confirmó). Paginados; el orden de {@code pageable} se ignora.
   */
  public Page<ReclamoPorRevisar> listar(EstadoReclamo estado, Pageable pageable) {
    List<ReclamoPorRevisar> filas =
        entityManager
            .createQuery(CONSULTA, ReclamoPorRevisar.class)
            .setParameter("estado", estado)
            .setFirstResult((int) pageable.getOffset())
            .setMaxResults(pageable.getPageSize())
            .getResultList();
    long total =
        entityManager
            .createQuery("select count(r) from Reclamo r " + FILTRO, Long.class)
            .setParameter("estado", estado)
            .getSingleResult();
    return new PageImpl<>(filas, pageable, total);
  }

  public ReclamoDetalle detalle(Long idReclamo) {
    Reclamo reclamo = buscar(idReclamo);
    return new ReclamoDetalle(
        reclamo.getId(),
        reclamo.getNumero(),
        reclamo.getCanal(),
        reclamo.getEstado(),
        reclamo.getConfirmadoEn(),
        reclamo.getDescripcion(),
        instalacion(reclamo.getIdInstalacion()),
        reclamo.getLatitud(),
        reclamo.getLongitud(),
        reclamo.getDireccion(),
        new Propuesta(
            categoria(reclamo.getIdCategoriaFallaPropuesta()),
            instalacion(reclamo.getIdInstalacionPropuesta()),
            reclamo.getFotoEsSemaforo()),
        mensajes.findByIdReclamoOrderByEnviadoEnAscIdAsc(idReclamo).stream()
            .map(Mensaje::de)
            .toList(),
        fotos.findByIdReclamoOrderByCreadoEnAscIdAsc(idReclamo).stream()
            .map(FotoReclamo::getId)
            .toList(),
        incidente(reclamo.getIdIncidente()));
  }

  /** Una foto, solo si es de ese reclamo. */
  public ArchivoFotoReclamo foto(Long idReclamo, Long idFoto) {
    FotoReclamo foto =
        fotos
            .findByIdAndIdReclamo(idFoto, idReclamo)
            .orElseThrow(
                () -> new NoEncontradoException("No existe la foto " + idFoto + " del reclamo."));
    return new ArchivoFotoReclamo(foto.getTipo(), almacenArchivos.leer(foto.getUbicacion()));
  }

  private Reclamo buscar(Long idReclamo) {
    return reclamos
        .findById(idReclamo)
        .orElseThrow(() -> new NoEncontradoException("No existe el reclamo " + idReclamo + "."));
  }

  private InstalacionReclamo instalacion(Long id) {
    Instalacion instalacion = id == null ? null : entityManager.find(Instalacion.class, id);
    return instalacion == null
        ? null
        : new InstalacionReclamo(
            instalacion.getId(),
            instalacion.getCodigo(),
            instalacion.getNombre(),
            instalacion.getLatitud(),
            instalacion.getLongitud());
  }

  private IncidenteGenerado incidente(Long id) {
    Incidente incidente = id == null ? null : entityManager.find(Incidente.class, id);
    return incidente == null
        ? null
        : new IncidenteGenerado(incidente.getId(), incidente.getNumero());
  }

  private CategoriaPropuesta categoria(Long id) {
    CategoriaFalla categoria = id == null ? null : entityManager.find(CategoriaFalla.class, id);
    return categoria == null
        ? null
        : new CategoriaPropuesta(categoria.getId(), categoria.getNombre());
  }
}
