package com.ciemsa.sigma.reclamos.infrastructure;

import com.ciemsa.sigma.reclamos.domain.CanalReclamo;
import com.ciemsa.sigma.reclamos.domain.EstadoReclamo;
import com.ciemsa.sigma.reclamos.domain.Reclamo;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface ReclamoRepository extends JpaRepository<Reclamo, Long> {

  /** En conversación hay a lo sumo una por chat (uq_reclamo_conversacion_abierta). */
  Optional<Reclamo> findByCanalAndIdChatAndEstado(
      CanalReclamo canal, String idChat, EstadoReclamo estado);

  /** El último que confirmó la persona después de {@code desde}, en cualquier estado posterior. */
  Optional<Reclamo> findFirstByCanalAndIdChatAndConfirmadoEnAfterOrderByConfirmadoEnDesc(
      CanalReclamo canal, String idChat, Instant desde);

  /**
   * Los reclamos en ese estado sin mensajes desde {@code limite} o antes: la tarea programada
   * abandona los que siguen En conversación (CU-23 *a).
   */
  List<Reclamo> findByEstadoAndUltimoMensajeEnLessThanEqual(EstadoReclamo estado, Instant limite);

  /**
   * Guarda la propuesta de la IA (#185) solo si el reclamo sigue Por revisar; devuelve 0 si el
   * Operador ya decidió. En su propia transacción, corta.
   *
   * <p>No sube {@code version}, a propósito: el Operador puede estar decidiendo con el reclamo ya
   * leído, y una sugerencia no puede darle un 409. En ese caso su decisión escribe todas las
   * columnas y la propuesta queda como él la leyó, igual que en la bitácora. Por eso {@link
   * Reclamo} no puede llevar {@code @DynamicUpdate}.
   */
  @Modifying
  @Transactional
  @Query(
      """
      update Reclamo r
      set r.idCategoriaFallaPropuesta = :idCategoriaFalla,
          r.idInstalacionPropuesta = :idInstalacion,
          r.modificadoEn = :ahora
      where r.id = :id and r.estado = com.ciemsa.sigma.reclamos.domain.EstadoReclamo.POR_REVISAR
      """)
  int guardarPropuesta(
      @Param("id") Long id,
      @Param("idCategoriaFalla") Long idCategoriaFalla,
      @Param("idInstalacion") Long idInstalacion,
      @Param("ahora") Instant ahora);
}
