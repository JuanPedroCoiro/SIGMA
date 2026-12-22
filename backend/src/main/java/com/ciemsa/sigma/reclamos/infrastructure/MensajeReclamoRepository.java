package com.ciemsa.sigma.reclamos.infrastructure;

import com.ciemsa.sigma.reclamos.domain.MensajeReclamo;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MensajeReclamoRepository extends JpaRepository<MensajeReclamo, Long> {

  /** La conversación del reclamo, en el orden en que se escribió. */
  List<MensajeReclamo> findByIdReclamoOrderByEnviadoEnAscIdAsc(Long idReclamo);
}
