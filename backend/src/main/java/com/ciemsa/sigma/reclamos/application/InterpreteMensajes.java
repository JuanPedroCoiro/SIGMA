package com.ciemsa.sigma.reclamos.application;

import com.ciemsa.sigma.reclamos.domain.ConsultaModelo;
import com.ciemsa.sigma.reclamos.domain.DatoReclamo;
import com.ciemsa.sigma.reclamos.domain.RespuestaModelo;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Lo que entiende el modelo de IA de un mensaje (#184): tapa los datos personales, llama por {@link
 * ClienteModelo} y valida la respuesta. Ante cualquier problema devuelve {@link
 * DatosInterpretados#NADA} y la conversación sigue con las preguntas fijas. Se llama fuera de una
 * transacción.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class InterpreteMensajes {

  private final ClienteModelo modelo;
  private final LectorRespuestaModelo lector;

  /** {@code preguntado} null si es el primer mensaje: todavía no se le preguntó nada. */
  DatosInterpretados interpretar(String texto, DatoReclamo preguntado) {
    if (!modelo.disponible()) {
      return DatosInterpretados.NADA;
    }
    ConsultaModelo consulta =
        new ConsultaModelo(EnmascaradorDatosPersonales.tapar(texto), preguntado);
    return modelo
        .llamar("interpretar", m -> m.interpretar(consulta))
        .map(this::validar)
        .orElse(DatosInterpretados.NADA);
  }

  private DatosInterpretados validar(RespuestaModelo respuesta) {
    Optional<DatosInterpretados> datos = lector.leer(respuesta.json());
    if (datos.isEmpty()) {
      log.warn("El modelo de IA dio una respuesta inválida: se sigue con las preguntas fijas");
    }
    return datos.orElse(DatosInterpretados.NADA);
  }
}
