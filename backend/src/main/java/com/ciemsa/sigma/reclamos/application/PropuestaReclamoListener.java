package com.ciemsa.sigma.reclamos.application;

import com.ciemsa.sigma.reclamos.domain.ReclamoRecibido;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Encola la propuesta de la IA (#185) recién después del commit de la confirmación y detrás del
 * mensaje que la trajo: la persona recibe su REC-nnnn sin esperar al modelo.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class PropuestaReclamoListener {

  private final ClienteModelo modelo;
  private final PropuestaReclamoService propuestas;
  private final ProcesadorMensajes procesador;

  @TransactionalEventListener
  void proponer(ReclamoRecibido evento) {
    if (!modelo.disponible()) {
      return;
    }
    Long idReclamo = evento.idReclamo();
    try {
      procesador.encolarTarea(idReclamo, "la propuesta", () -> propuestas.proponer(idReclamo));
    } catch (TaskRejectedException ex) {
      log.warn("El reclamo {} queda sin propuesta de la IA: la cola está llena.", idReclamo);
    }
  }
}
