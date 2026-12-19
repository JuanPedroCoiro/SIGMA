package com.ciemsa.sigma.reclamos.application;

import com.ciemsa.sigma.reclamos.domain.EstadoReclamo;
import com.ciemsa.sigma.reclamos.domain.Reclamo;
import com.ciemsa.sigma.reclamos.infrastructure.ReclamoRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Abandona las conversaciones sin respuesta durante {@link Reclamo#INACTIVIDAD_MAXIMA} (CU-23 *a):
 * no llegan a la bandeja del Operador. El tope de 15 mensajes lo aplica la conversación (#184).
 */
@Service
@RequiredArgsConstructor
public class AbandonoReclamosService {

  private final ReclamoRepository reclamos;
  private final Clock clock;

  /**
   * Cada minuto, así un reclamo queda abandonado a lo sumo un minuto después de cumplir el plazo.
   * Si la persona escribe justo mientras corre, el bloqueo optimista hace fallar esta pasada y la
   * siguiente ya no lo encuentra inactivo.
   */
  @Scheduled(fixedDelay = 1, initialDelay = 1, timeUnit = TimeUnit.MINUTES)
  @Transactional
  public void abandonarInactivos() {
    Instant ahora = clock.instant();
    reclamos
        .findByEstadoAndUltimoMensajeEnLessThanEqual(
            EstadoReclamo.EN_CONVERSACION, ahora.minus(Reclamo.INACTIVIDAD_MAXIMA))
        .forEach(reclamo -> reclamo.abandonar(ahora));
  }
}
