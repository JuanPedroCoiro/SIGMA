package com.ciemsa.sigma.reclamos.application;

import com.ciemsa.sigma.reclamos.domain.CanalMensajeria;
import com.ciemsa.sigma.reclamos.domain.MensajeEntrante;

/**
 * Límite entre el canal (#183) y la conversación (#184): el canal le entrega acá cada mensaje,
 * normalizado y sin repetidos, en el orden en que llegó.
 *
 * <p>Se llama en el hilo del proceso de mensajes y fuera de una transacción. La implementación abre
 * sus propias transacciones, cortas, y llama al {@code canal} después del commit, nunca adentro.
 */
public interface ReceptorMensajes {

  void recibir(MensajeEntrante mensaje, CanalMensajeria canal);
}
