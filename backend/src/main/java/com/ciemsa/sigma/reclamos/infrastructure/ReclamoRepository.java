package com.ciemsa.sigma.reclamos.infrastructure;

import com.ciemsa.sigma.reclamos.domain.EstadoReclamo;
import com.ciemsa.sigma.reclamos.domain.Reclamo;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReclamoRepository extends JpaRepository<Reclamo, Long> {

  /**
   * Los reclamos en ese estado sin mensajes desde {@code limite} o antes: la tarea programada
   * abandona los que siguen En conversación (CU-23 *a).
   */
  List<Reclamo> findByEstadoAndUltimoMensajeEnLessThanEqual(EstadoReclamo estado, Instant limite);
}
