package com.ciemsa.sigma.reclamos.infrastructure;

import com.ciemsa.sigma.reclamos.domain.CanalReclamo;
import com.ciemsa.sigma.reclamos.domain.EstadoReclamo;
import com.ciemsa.sigma.reclamos.domain.Reclamo;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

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
}
