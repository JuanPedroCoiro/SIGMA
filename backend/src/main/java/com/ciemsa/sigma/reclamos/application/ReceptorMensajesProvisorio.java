package com.ciemsa.sigma.reclamos.application;

import com.ciemsa.sigma.reclamos.domain.CanalMensajeria;
import com.ciemsa.sigma.reclamos.domain.MensajeEntrante;
import org.springframework.stereotype.Component;

/**
 * Provisorio hasta la conversación (#184): contesta un texto fijo para probar la ida y la vuelta.
 * No crea reclamos ni guarda mensajes. El #184 borra esta clase y pone su implementación.
 */
@Component
class ReceptorMensajesProvisorio implements ReceptorMensajes {

  static final String RESPUESTA = "Recibimos tu mensaje.";

  @Override
  public void recibir(MensajeEntrante mensaje, CanalMensajeria canal) {
    canal.enviarTexto(mensaje.idChat(), RESPUESTA);
  }
}
