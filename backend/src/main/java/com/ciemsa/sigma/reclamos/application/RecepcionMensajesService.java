package com.ciemsa.sigma.reclamos.application;

import com.ciemsa.sigma.reclamos.domain.MensajeEntrante;
import com.ciemsa.sigma.reclamos.infrastructure.MensajeRecibidoRepository;
import java.time.Clock;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.stereotype.Service;

/**
 * Camino común de todos los canales, en el hilo del pedido: descarta los repetidos y encola el
 * mensaje para procesarlo aparte. Sin transacción propia: la marca se guarda y se confirma antes de
 * encolar, así ningún mensaje se encola dos veces.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RecepcionMensajesService {

  private final MensajeRecibidoRepository recibidos;
  private final ProcesadorMensajes procesador;
  private final Clock clock;

  /**
   * True si el mensaje es nuevo y quedó encolado; false si ya se había recibido. Lanza {@link
   * CanalSaturadoException} si no se pudo encolar, y en ese caso borra la marca para que el
   * reintento del canal entre.
   */
  public boolean aceptar(MensajeEntrante mensaje) {
    String canal = mensaje.canal().name();
    if (recibidos.registrarSiEsNuevo(canal, mensaje.idExterno(), clock.instant()) == 0) {
      log.debug("Mensaje {} de {} repetido: se descarta", mensaje.idExterno(), canal);
      return false;
    }
    try {
      procesador.encolar(mensaje);
      return true;
    } catch (TaskRejectedException ex) {
      recibidos.borrar(mensaje.canal(), mensaje.idExterno());
      log.warn(
          "Mensaje {} de {} rechazado: la cola está llena o la app se está apagando",
          mensaje.idExterno(),
          canal);
      throw new CanalSaturadoException();
    }
  }
}
