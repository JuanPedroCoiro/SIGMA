package com.ciemsa.sigma.reclamos.infrastructure;

import com.ciemsa.sigma.reclamos.domain.FotoReclamo;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FotoReclamoRepository extends JpaRepository<FotoReclamo, Long> {

  /** Las fotos del reclamo, en el orden en que llegaron. */
  List<FotoReclamo> findByIdReclamoOrderByCreadoEnAscIdAsc(Long idReclamo);

  /** Para el tope de {@link FotoReclamo#MAXIMO_POR_RECLAMO}. */
  long countByIdReclamo(Long idReclamo);
}
