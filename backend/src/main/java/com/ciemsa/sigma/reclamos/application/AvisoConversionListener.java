package com.ciemsa.sigma.reclamos.application;

import com.ciemsa.sigma.reclamos.domain.CanalMensajeria;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Manda el aviso de la conversión recién después del commit y desde el hilo de los canales: si la
 * conversión no se guarda no se avisa, y si el envío falla la conversión queda igual.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class AvisoConversionListener {

  private final CanalesMensajeria canales;
  private final EnvioRespuestas envio;
  private final ProcesadorMensajes procesador;

  @TransactionalEventListener
  void avisar(AvisoConversion aviso) {
    if (!canales.habilitado(aviso.canal())) {
      log.warn(
          "No se avisó la conversión del reclamo {}: el canal {} no está habilitado.",
          aviso.idReclamo(),
          aviso.canal());
      return;
    }
    CanalMensajeria canal = canales.de(aviso.canal());
    RespuestaConversacion respuesta =
        RespuestaConversacion.texto(
            "Tu reclamo %s generó el incidente %s."
                .formatted(aviso.numeroReclamo(), aviso.numeroIncidente()));
    try {
      procesador.encolarTarea(
          aviso.idReclamo(),
          "el aviso",
          () -> envio.enviar(canal, aviso.idChat(), aviso.idReclamo(), respuesta));
    } catch (TaskRejectedException ex) {
      log.warn("No se avisó la conversión del reclamo {}: la cola está llena.", aviso.idReclamo());
    }
  }
}
