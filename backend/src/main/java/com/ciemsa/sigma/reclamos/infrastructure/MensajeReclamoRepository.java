package com.ciemsa.sigma.reclamos.infrastructure;

import com.ciemsa.sigma.reclamos.domain.AutorMensaje;
import com.ciemsa.sigma.reclamos.domain.MensajeReclamo;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MensajeReclamoRepository extends JpaRepository<MensajeReclamo, Long> {

  /** Para el tope de mensajes de la persona. */
  long countByIdReclamoAndAutor(Long idReclamo, AutorMensaje autor);

  /** La conversación del reclamo, en el orden en que se escribió. */
  List<MensajeReclamo> findByIdReclamoOrderByEnviadoEnAscIdAsc(Long idReclamo);
}
