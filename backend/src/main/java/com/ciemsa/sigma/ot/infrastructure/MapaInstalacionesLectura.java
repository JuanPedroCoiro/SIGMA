package com.ciemsa.sigma.ot.infrastructure;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Tuple;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

/**
 * Estado de las instalaciones activas para el mapa (HU-11, CU-20) en una sola consulta agregada,
 * sin cargar entidades ni consultar por instalación. SQL nativo por el UNION ALL de OTs e
 * incidentes y por {@code count(*) FILTER}.
 *
 * <p>Cada falla abierta se clasifica en una situación:
 *
 * <ul>
 *   <li>{@code EN_ESPERA}: OT en pausa por un motivo que reinicia el SLA (no vence hasta reanudar,
 *       como en {@code OrdenTrabajo.estaVencida}) o incidente en espera de un tercero (no tiene
 *       OT).
 *   <li>{@code VENCIDA}: la fecha límite ya pasó, estricto como {@code estaVencida}. La fecha
 *       límite es la que dejó {@code ReglaSLA.calcularVencimiento} al generar o reanudar la OT: acá
 *       no se recalcula.
 *   <li>{@code EN_PLAZO}: el resto, incluidas las OTs sin SLA definido (fecha límite nula).
 * </ul>
 *
 * <p>Las coordenadas no se filtran: son obligatorias en la tabla instalacion.
 */
@Repository
@RequiredArgsConstructor
public class MapaInstalacionesLectura {

  private static final String CONSULTA =
      """
      WITH fallas AS (
          SELECT o.id_instalacion,
                 CASE WHEN p.motivo IN (:motivosQueReinician) THEN 'EN_ESPERA'
                      WHEN o.fecha_limite < :ahora THEN 'VENCIDA'
                      ELSE 'EN_PLAZO' END AS situacion,
                 CASE WHEN p.motivo IN (:motivosQueReinician) THEN NULL
                      ELSE o.fecha_limite END AS limite
          FROM orden_trabajo o
              LEFT JOIN pausa_ot p
                  ON p.id_orden_trabajo = o.id_orden_trabajo AND p.fin IS NULL
          WHERE o.id_incidente IS NOT NULL AND o.estado IN (:estadosEnCurso)
          UNION ALL
          SELECT i.id_instalacion, 'EN_ESPERA', CAST(NULL AS TIMESTAMPTZ)
          FROM incidente i
          WHERE i.estado = :incidenteEnEspera
      )
      SELECT inst.id_instalacion, inst.codigo, inst.nombre, inst.ruta_zona, inst.latitud,
             inst.longitud,
             count(f.situacion) AS fallas_abiertas,
             count(*) FILTER (WHERE f.situacion = 'VENCIDA') AS vencidas,
             count(*) FILTER (WHERE f.situacion = 'EN_PLAZO') AS en_plazo,
             count(*) FILTER (WHERE f.situacion = 'EN_ESPERA') AS en_espera,
             min(f.limite) AS proximo_vencimiento
      FROM instalacion inst
          LEFT JOIN fallas f ON f.id_instalacion = inst.id_instalacion
      WHERE inst.activa
      GROUP BY inst.id_instalacion
      ORDER BY inst.codigo
      """;

  private final EntityManager entityManager;

  /**
   * Las instalaciones activas ordenadas por código. Los estados y motivos llegan como texto, tal
   * como están en la base; {@code motivosQueReinician} no puede estar vacía ({@code IN ()} no es
   * SQL válido).
   */
  public List<FilaMapaInstalacion> filas(
      Instant ahora,
      Collection<String> estadosEnCurso,
      Collection<String> motivosQueReinician,
      String incidenteEnEspera) {
    @SuppressWarnings("unchecked")
    List<Tuple> tuplas =
        entityManager
            .createNativeQuery(CONSULTA, Tuple.class)
            .setParameter("ahora", ahora)
            .setParameter("estadosEnCurso", estadosEnCurso)
            .setParameter("motivosQueReinician", motivosQueReinician)
            .setParameter("incidenteEnEspera", incidenteEnEspera)
            .getResultList();
    return tuplas.stream().map(MapaInstalacionesLectura::fila).toList();
  }

  private static FilaMapaInstalacion fila(Tuple t) {
    return new FilaMapaInstalacion(
        ((Number) t.get("id_instalacion")).longValue(),
        (String) t.get("codigo"),
        (String) t.get("nombre"),
        (String) t.get("ruta_zona"),
        (BigDecimal) t.get("latitud"),
        (BigDecimal) t.get("longitud"),
        cantidad(t, "fallas_abiertas"),
        cantidad(t, "vencidas"),
        cantidad(t, "en_plazo"),
        cantidad(t, "en_espera"),
        ColumnasNativas.instante(t.get("proximo_vencimiento"), "proximo_vencimiento"));
  }

  private static long cantidad(Tuple t, String columna) {
    return ((Number) t.get(columna)).longValue();
  }
}
