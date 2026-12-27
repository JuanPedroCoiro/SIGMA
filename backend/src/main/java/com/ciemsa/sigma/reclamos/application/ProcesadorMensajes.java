package com.ciemsa.sigma.reclamos.application;

import com.ciemsa.sigma.reclamos.domain.CanalMensajeria;
import com.ciemsa.sigma.reclamos.domain.CanalNoDisponibleException;
import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje.BotonElegido;
import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje.NoAdmitido;
import com.ciemsa.sigma.reclamos.domain.MensajeEntrante;
import com.ciemsa.sigma.shared.logs.ExcepcionSinMensaje;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.task.TaskDecorator;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;

/**
 * Procesa los mensajes de los canales fuera del pedido HTTP, en un solo hilo: los de un mismo chat
 * salen en el orden en que llegaron, y a esta escala alcanza. Si uno falla, queda en el log y sigue
 * el siguiente. No abre transacciones: la {@link ConversacionService} abre las suyas.
 *
 * <p>El executor no es un bean, así no reemplaza al executor por defecto de Spring Boot. Al apagar,
 * termina lo encolado (hasta {@link #ESPERA_AL_APAGAR}) y deja de aceptar mensajes nuevos.
 */
@Slf4j
@Component
public class ProcesadorMensajes implements DisposableBean {

  static final String NO_ADMITIDO = "Por ahora puedo recibir texto, fotos y tu ubicación.";
  static final Duration ESPERA_AL_APAGAR = Duration.ofSeconds(20);

  private final CanalesMensajeria canales;
  private final ConversacionService conversacion;
  private final ThreadPoolTaskExecutor executor;

  public ProcesadorMensajes(
      CanalesMensajeria canales,
      ConversacionService conversacion,
      @Value("${sigma.canales.cola-maxima}") int colaMaxima) {
    this.canales = canales;
    this.conversacion = conversacion;
    this.executor = new ThreadPoolTaskExecutor();
    executor.setCorePoolSize(1);
    executor.setMaxPoolSize(1);
    executor.setQueueCapacity(colaMaxima);
    executor.setThreadNamePrefix("canal-");
    executor.setTaskDecorator(new CopiaContextoDeLogs());
    executor.setWaitForTasksToCompleteOnShutdown(true);
    executor.setAwaitTerminationMillis(ESPERA_AL_APAGAR.toMillis());
    executor.initialize();
  }

  /**
   * Encola el mensaje. Lanza {@link TaskRejectedException} si la cola está llena o si la app se
   * está apagando.
   */
  public void encolar(MensajeEntrante mensaje) {
    executor.execute(() -> procesar(mensaje));
  }

  /**
   * Encola algo de un reclamo que no contesta un mensaje (un aviso, la propuesta de la IA), detrás
   * de lo que ya está en la cola. {@code nombre} es para el log. Lanza {@link
   * TaskRejectedException} como {@link #encolar}.
   */
  void encolarTarea(Long idReclamo, String nombre, Runnable tarea) {
    executor.execute(
        () -> {
          try {
            tarea.run();
          } catch (RuntimeException ex) {
            log.error(
                "Falló {} del reclamo {} ({})",
                nombre,
                idReclamo,
                ex.getClass().getSimpleName(),
                ExcepcionSinMensaje.de(ex));
          }
        });
  }

  /**
   * Para los tests: espera a que termine todo lo encolado hasta ahora. Con un solo hilo, cuando
   * corre esta tarea vacía ya se procesó lo anterior.
   */
  public void esperarCola(Duration espera)
      throws InterruptedException, ExecutionException, TimeoutException {
    executor.submit(() -> {}).get(espera.toMillis(), TimeUnit.MILLISECONDS);
  }

  @Override
  public void destroy() {
    executor.shutdown();
  }

  void procesar(MensajeEntrante mensaje) {
    try {
      CanalMensajeria canal = canales.de(mensaje.canal());
      switch (mensaje.contenido()) {
        case BotonElegido boton -> {
          confirmar(canal, boton, mensaje);
          conversacion.recibir(mensaje, canal);
        }
        case NoAdmitido _ -> canal.enviarTexto(mensaje.idChat(), NO_ADMITIDO);
        default -> conversacion.recibir(mensaje, canal);
      }
    } catch (RuntimeException ex) {
      log.error(
          "Falló el proceso del mensaje {} de {} ({})",
          mensaje.idExterno(),
          mensaje.canal(),
          ex.getClass().getSimpleName(),
          ExcepcionSinMensaje.de(ex));
    }
  }

  /**
   * Si la confirmación falla (por ejemplo, un callback vencido porque la app estaba apagada), la
   * elección se entrega igual: la persona ya eligió.
   */
  private static void confirmar(
      CanalMensajeria canal, BotonElegido boton, MensajeEntrante mensaje) {
    try {
      canal.confirmarEleccion(boton);
    } catch (CanalNoDisponibleException ex) {
      log.warn(
          "No se pudo confirmar la elección del mensaje {} de {}: {}",
          mensaje.idExterno(),
          mensaje.canal(),
          ex.getMessage());
    }
  }

  /** El id de correlación del pedido (y el usuario, en el simulado) llega al hilo del proceso. */
  private static final class CopiaContextoDeLogs implements TaskDecorator {
    @Override
    public Runnable decorate(Runnable tarea) {
      Map<String, String> contexto = MDC.getCopyOfContextMap();
      return () -> {
        if (contexto != null) {
          MDC.setContextMap(contexto);
        }
        try {
          tarea.run();
        } finally {
          MDC.clear();
        }
      };
    }
  }
}
