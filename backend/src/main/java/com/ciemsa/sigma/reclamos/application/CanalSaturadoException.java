package com.ciemsa.sigma.reclamos.application;

import com.ciemsa.sigma.shared.domain.ServicioNoDisponibleException;

/**
 * El mensaje no se pudo encolar: la cola está llena o la app se está apagando (503). El canal lo
 * reintenta; Telegram lo hace solo.
 */
public class CanalSaturadoException extends ServicioNoDisponibleException {

  public CanalSaturadoException() {
    super("canal-saturado", "No podemos recibir mensajes en este momento. Reintentá en un rato.");
  }
}
