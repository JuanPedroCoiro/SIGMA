package com.ciemsa.sigma.pendientes;

import com.ciemsa.sigma.ot.domain.EstadoIncidente;
import com.ciemsa.sigma.ot.domain.EstadoOT;
import com.ciemsa.sigma.ot.domain.TipoOT;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Tablero de pendientes (CU-9, HU-04): solo consultas. Lee OTs e incidentes con joins a las
 * instalaciones y cuadrillas, sin pasar por las entidades de esos módulos.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PendientesService {

  /** Las OTs que todavía requieren acción. */
  private static final List<EstadoOT> ESTADOS_PENDIENTES = EstadoOT.EN_CURSO;

  // La pausa abierta es a lo sumo una (uq_pausa_ot_abierta): el join no duplica filas.
  private static final String CONSULTA_ORDENES =
      """
    select new com.ciemsa.sigma.pendientes.FilaOrdenPendiente(
        o.id, o.numero, o.tipo, o.estado, o.estadoAnteriorPausa, inc.prioridad, o.fechaLimite,
        ins.codigo, ins.nombre, c.nombre, o.fechaEjecucion, o.fechaPrevista, inc.numero,
        p.motivo, p.detalle, p.inicio, o.creadoEn)
    from OrdenTrabajo o
        join Instalacion ins on ins.id = o.idInstalacion
        left join o.incidente inc
        left join Cuadrilla c on c.id = o.idCuadrilla
        left join o.pausas p on p.fin is null
    where o.estado in :estados""";

  private static final String POR_VENCIMIENTO =
      VencimientoSinEntidad.ORDEN_JPQL + ", o.creadoEn, o.id";

  // ALTA, MEDIA, BAJA y al final las preventivas (sin prioridad); el texto ordenaría ALTA, BAJA.
  private static final String POR_PRIORIDAD =
      """
    case inc.prioridad
        when com.ciemsa.sigma.ot.domain.Prioridad.ALTA then 0
        when com.ciemsa.sigma.ot.domain.Prioridad.MEDIA then 1
        when com.ciemsa.sigma.ot.domain.Prioridad.BAJA then 2
        else 3
    end, o.fechaLimite, o.creadoEn, o.id""";

  private static final String POR_CREACION = "o.creadoEn, o.id";

  private final EntityManager entityManager;
  private final Clock clock;

  /**
   * OTs abiertas, paginadas en el orden pedido. Con {@code estado}, solo las de ese estado (por
   * ejemplo, las pendientes de asignar desde el inicio, #72); si no es un estado abierto, la página
   * viene vacía. Con {@code tipo}, solo las correctivas o las preventivas (HU-06). El orden de
   * {@code pageable} se ignora.
   */
  public Page<OrdenPendiente> ordenes(
      CriterioOrden criterio, EstadoOT estado, TipoOT tipo, Pageable pageable) {
    List<EstadoOT> estados =
        estado == null
            ? ESTADOS_PENDIENTES
            : ESTADOS_PENDIENTES.stream().filter(estado::equals).toList();
    if (estados.isEmpty()) {
      return Page.empty(pageable);
    }
    // El filtro se agrega solo si viene: «:tipo is null» con un parámetro nulo no siempre lo
    // resuelve PostgreSQL.
    String filtroTipo = tipo == null ? "" : " and o.tipo = :tipo";
    TypedQuery<FilaOrdenPendiente> consulta =
        entityManager
            .createQuery(
                CONSULTA_ORDENES + filtroTipo + " order by " + ordenDe(criterio),
                FilaOrdenPendiente.class)
            .setParameter("estados", estados)
            .setFirstResult((int) pageable.getOffset())
            .setMaxResults(pageable.getPageSize());
    TypedQuery<Long> conteo =
        entityManager
            .createQuery(
                "select count(o) from OrdenTrabajo o where o.estado in :estados" + filtroTipo,
                Long.class)
            .setParameter("estados", estados);
    if (tipo != null) {
      consulta.setParameter("tipo", tipo);
      conteo.setParameter("tipo", tipo);
    }
    List<FilaOrdenPendiente> filas = consulta.getResultList();
    long total = conteo.getSingleResult();
    Instant ahora = Instant.now(clock);
    return new PageImpl<>(
        filas.stream().map(fila -> OrdenPendiente.de(fila, ahora)).toList(), pageable, total);
  }

  /** Incidentes en espera de tercero, del más viejo al más nuevo. Son pocos: no se paginan. */
  public List<IncidenteEnEspera> incidentesEnEspera() {
    return entityManager
        .createQuery(
            """
        select new com.ciemsa.sigma.pendientes.IncidenteEnEspera(
            i.id, i.numero, i.prioridad, ins.codigo, ins.nombre,
            i.descripcion, i.tercero, i.causa, i.creadoEn)
        from Incidente i
            join Instalacion ins on ins.id = i.idInstalacion
        where i.estado = :estado
        order by i.creadoEn, i.id""",
            IncidenteEnEspera.class)
        .setParameter("estado", EstadoIncidente.EN_ESPERA_TERCERO)
        .getResultList();
  }

  private static String ordenDe(CriterioOrden criterio) {
    return switch (criterio) {
      case VENCIMIENTO -> POR_VENCIMIENTO;
      case PRIORIDAD -> POR_PRIORIDAD;
      case CREACION -> POR_CREACION;
    };
  }
}
