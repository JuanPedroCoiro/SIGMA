package com.ciemsa.sigma.pendientes;

import com.ciemsa.sigma.ot.domain.EstadoOT;
import com.ciemsa.sigma.ot.domain.OrdenTrabajo;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * OTs cerradas técnicamente que esperan la verificación remota (HU-09, CU-5 3b, #167): solo
 * consultas. Las que la llevan salen de {@link OrdenTrabajo#ORIGENES_CON_VERIFICACION}, la misma
 * regla que {@link OrdenTrabajo#requiereVerificacion()}; las preventivas no tienen origen y quedan
 * afuera. Cuenta la verificación del último cierre: al volver a cerrarse se borra y la OT vuelve a
 * la lista. Con «no comunica» pasa a Asignada y sale por el estado. La que espera hace más tiempo,
 * primero.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PorVerificarService {

  private static final String FILTRO =
      """
    where o.estado = :estado
        and inc.origen in :origenes
        and o.resultadoVerificacion is null
    """;

  private static final String CONSULTA =
      PorValidarService.SELECT_FILAS + FILTRO + PorValidarService.ORDEN;

  private static final String CUENTA =
      "select count(o) from OrdenTrabajo o left join o.incidente inc\n" + FILTRO;

  private final EntityManager entityManager;

  /** Paginadas; el orden de {@code pageable} se ignora. */
  public Page<OrdenPorVerificar> ordenes(Pageable pageable) {
    List<FilaOrdenPorValidar> filas =
        conParametros(entityManager.createQuery(CONSULTA, FilaOrdenPorValidar.class))
            .setFirstResult((int) pageable.getOffset())
            .setMaxResults(pageable.getPageSize())
            .getResultList();
    long total = conParametros(entityManager.createQuery(CUENTA, Long.class)).getSingleResult();
    return new PageImpl<>(filas.stream().map(OrdenPorVerificar::de).toList(), pageable, total);
  }

  private static <T> TypedQuery<T> conParametros(TypedQuery<T> consulta) {
    return consulta
        .setParameter("estado", EstadoOT.CERRADA_TECNICA)
        .setParameter("origenes", OrdenTrabajo.ORIGENES_CON_VERIFICACION);
  }
}
