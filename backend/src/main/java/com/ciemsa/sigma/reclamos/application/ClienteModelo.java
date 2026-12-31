package com.ciemsa.sigma.reclamos.application;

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
import java.util.function.Function;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;

/**
 * La única puerta al modelo de IA (#184, #185), para la conversación y para la propuesta: controla
 * el gasto, corta por tiempo y convierte cualquier falla en una respuesta vacía. Quien llama tapa
 * antes los datos personales y valida después la respuesta. Se llama fuera de una transacción.
 */
@Slf4j
@Component
class ClienteModelo {

  private final Optional<ModeloIA> modelo;
  private final GastoModeloService gasto;
  private final Duration timeout;

  ClienteModelo(
      ObjectProvider<ModeloIA> modelo, GastoModeloService gasto, PropiedadesIa propiedades) {
    this.modelo = Optional.ofNullable(modelo.getIfAvailable());
    this.gasto = gasto;
    this.timeout = propiedades.timeout();
  }

  /** Si hay un proveedor configurado; no dice si responde ni si queda presupuesto. */
  boolean disponible() {
    return modelo.isPresent();
  }

  /**
   * Vacío si no hay modelo, si se llegó al tope o si la llamada falló. {@code operacion} es solo
   * para el log.
   */
  Optional<RespuestaModelo> llamar(String operacion, Function<ModeloIA, RespuestaModelo> pedido) {
    if (modelo.isEmpty()) {
      return Optional.empty();
    }
    try {
      if (!gasto.quedaMargen()) {
        return Optional.empty();
      }
      Optional<RespuestaModelo> respuesta = medir(operacion, modelo.get(), pedido);
      gasto.registrar(
          respuesta.map(RespuestaModelo::tokensEntrada).orElse(0L),
          respuesta.map(RespuestaModelo::tokensSalida).orElse(0L));
      return respuesta;
    } catch (DataAccessException ex) {
      log.warn(
          "No se pudo controlar el gasto del modelo de IA ({}): se sigue sin él",
          ex.getClass().getSimpleName());
      return Optional.empty();
    }
  }

  /** Deja en el log cuánto tardó, también si falló o se cortó. Nunca los textos. */
  private Optional<RespuestaModelo> medir(
      String operacion, ModeloIA modelo, Function<ModeloIA, RespuestaModelo> pedido) {
    long inicio = System.nanoTime();
    Optional<RespuestaModelo> respuesta = ejecutar(modelo, pedido);
    log.info(
        "Modelo de IA: operación={} respondió={} ms={} tokensEntrada={} tokensSalida={}",
        operacion,
        respuesta.isPresent() ? "sí" : "no",
        TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - inicio),
        respuesta.map(RespuestaModelo::tokensEntrada).orElse(0L),
        respuesta.map(RespuestaModelo::tokensSalida).orElse(0L));
    return respuesta;
  }

  /**
   * En un hilo aparte, para cortar por el tiempo total: un timeout de lectura HTTP empieza de nuevo
   * con cada byte. De un error se loguea solo la clase, porque el mensaje puede traer el texto; el
   * de {@link ModeloNoDisponibleException} es seguro y dice el status.
   */
  private Optional<RespuestaModelo> ejecutar(
      ModeloIA modelo, Function<ModeloIA, RespuestaModelo> pedido) {
    FutureTask<RespuestaModelo> llamada =
        new FutureTask<>(() -> Objects.requireNonNull(pedido.apply(modelo)));
    Thread.ofVirtual().name("modelo-ia").start(llamada);
    try {
      return Optional.of(llamada.get(timeout.toMillis(), TimeUnit.MILLISECONDS));
    } catch (TimeoutException ex) {
      llamada.cancel(true);
      log.warn("El modelo de IA no respondió en {}: se sigue sin él", timeout);
    } catch (ExecutionException ex) {
      log.warn(
          "Falló el modelo de IA ({}): se sigue sin él",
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
