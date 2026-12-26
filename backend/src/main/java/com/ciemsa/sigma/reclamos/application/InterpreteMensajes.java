package com.ciemsa.sigma.reclamos.application;

import com.ciemsa.sigma.reclamos.domain.ConsultaModelo;
import com.ciemsa.sigma.reclamos.domain.DatoReclamo;
import com.ciemsa.sigma.reclamos.domain.ModeloIA;
import com.ciemsa.sigma.reclamos.domain.ModeloNoDisponibleException;
import com.ciemsa.sigma.reclamos.domain.RespuestaModelo;
import com.ciemsa.sigma.reclamos.infrastructure.ia.PropiedadesIa;
import java.time.Duration;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;

/**
 * La única puerta al modelo de IA (#184): tapa los datos personales, controla el gasto, corta por
 * tiempo y valida la respuesta. Ante cualquier problema devuelve {@link DatosInterpretados#NADA} y
 * la conversación sigue con las preguntas fijas: nunca lanza. Se llama fuera de una transacción.
 */
@Slf4j
@Component
class InterpreteMensajes {

  private final Optional<ModeloIA> modelo;
  private final LectorRespuestaModelo lector;
  private final GastoModeloService gasto;
  private final Duration timeout;

  InterpreteMensajes(
      ObjectProvider<ModeloIA> modelo,
      LectorRespuestaModelo lector,
      GastoModeloService gasto,
      PropiedadesIa propiedades) {
    this.modelo = Optional.ofNullable(modelo.getIfAvailable());
    this.lector = lector;
    this.gasto = gasto;
    this.timeout = propiedades.timeout();
  }

  /** {@code preguntado} null si es el primer mensaje: todavía no se le preguntó nada. */
  DatosInterpretados interpretar(String texto, DatoReclamo preguntado) {
    if (modelo.isEmpty()) {
      return DatosInterpretados.NADA;
    }
    try {
      if (!gasto.quedaMargen()) {
        return DatosInterpretados.NADA;
      }
      ConsultaModelo consulta =
          new ConsultaModelo(EnmascaradorDatosPersonales.tapar(texto), preguntado);
      Optional<RespuestaModelo> respuesta = llamar(modelo.get(), consulta);
      gasto.registrar(
          respuesta.map(RespuestaModelo::tokensEntrada).orElse(0L),
          respuesta.map(RespuestaModelo::tokensSalida).orElse(0L));
      return respuesta.map(this::validar).orElse(DatosInterpretados.NADA);
    } catch (DataAccessException ex) {
      log.warn(
          "No se pudo controlar el gasto del modelo de IA ({}): se sigue sin él",
          ex.getClass().getSimpleName());
      return DatosInterpretados.NADA;
    }
  }

  private DatosInterpretados validar(RespuestaModelo respuesta) {
    Optional<DatosInterpretados> datos = lector.leer(respuesta.json());
    if (datos.isEmpty()) {
      log.warn("El modelo de IA dio una respuesta inválida: se sigue con las preguntas fijas");
    }
    return datos.orElse(DatosInterpretados.NADA);
  }

  /**
   * En un hilo aparte, para cortar por el tiempo total: un timeout de lectura HTTP empieza de nuevo
   * con cada byte. De un error se loguea solo la clase, porque el mensaje puede traer el texto; el
   * de {@link ModeloNoDisponibleException} es seguro y dice el status.
   */
  private Optional<RespuestaModelo> llamar(ModeloIA modelo, ConsultaModelo consulta) {
    FutureTask<RespuestaModelo> llamada =
        new FutureTask<>(() -> Objects.requireNonNull(modelo.interpretar(consulta)));
    Thread.ofVirtual().name("modelo-ia").start(llamada);
    try {
      return Optional.of(llamada.get(timeout.toMillis(), TimeUnit.MILLISECONDS));
    } catch (TimeoutException ex) {
      llamada.cancel(true);
      log.warn("El modelo de IA no respondió en {}: se sigue con las preguntas fijas", timeout);
    } catch (ExecutionException ex) {
      log.warn(
          "Falló el modelo de IA ({}): se sigue con las preguntas fijas",
          ex.getCause() instanceof ModeloNoDisponibleException falla
              ? falla.getMessage()
              : ex.getCause().getClass().getSimpleName());
    } catch (InterruptedException ex) {
      llamada.cancel(true);
      Thread.currentThread().interrupt();
    }
    return Optional.empty();
  }
}
