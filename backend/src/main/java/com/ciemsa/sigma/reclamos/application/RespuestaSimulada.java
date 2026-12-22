package com.ciemsa.sigma.reclamos.application;

import com.ciemsa.sigma.reclamos.domain.Opcion;
import com.ciemsa.sigma.reclamos.infrastructure.simulado.CanalSimulado;
import java.time.Instant;
import java.util.List;

/** Lo que SIGMA le contestó a la persona en el canal simulado. */
public record RespuestaSimulada(
    CanalSimulado.TipoRespuesta tipo, String texto, List<Opcion> opciones, Instant enviadaEn) {

  static RespuestaSimulada de(CanalSimulado.Respuesta respuesta) {
    return new RespuestaSimulada(
        respuesta.tipo(), respuesta.texto(), respuesta.opciones(), respuesta.enviadaEn());
  }
}
