package com.ciemsa.sigma.reclamos.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ciemsa.sigma.reclamos.domain.CanalMensajeria;
import com.ciemsa.sigma.reclamos.domain.CanalNoDisponibleException;
import com.ciemsa.sigma.reclamos.domain.CanalReclamo;
import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje;
import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje.BotonElegido;
import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje.NoAdmitido;
import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje.Texto;
import com.ciemsa.sigma.reclamos.domain.MensajeEntrante;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.slf4j.MDC;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.core.task.TaskRejectedException;

/** Proceso asíncrono de los mensajes (#183), sin Spring: un solo hilo, en orden y sin frenarse. */
@ExtendWith(OutputCaptureExtension.class)
class ProcesadorMensajesTest {

  private static final Duration ESPERA = Duration.ofSeconds(5);
  private static final String CHAT = "chat-privado-99";

  private CanalMensajeria canal;
  private ConversacionService conversacion;
  private ProcesadorMensajes procesador;

  @BeforeEach
  void setUp() {
    canal = mock(CanalMensajeria.class);
    when(canal.canal()).thenReturn(CanalReclamo.SIMULADO);
    conversacion = mock(ConversacionService.class);
    procesador = nuevoProcesador(10);
  }

  @AfterEach
  void tearDown() {
    procesador.destroy();
  }

  @Test
  void procesar_fallaUnMensaje_elSiguienteSeProcesaIgualYQuedaEnElLog(CapturedOutput salida)
      throws Exception {
    MensajeEntrante primero = mensaje("ext-1", new Texto("texto que no va al log"));
    MensajeEntrante segundo = mensaje("ext-2", new Texto("otro"));
    doThrow(new IllegalStateException("falla de prueba"))
        .when(conversacion)
        .recibir(primero, canal);

    procesador.encolar(primero);
    procesador.encolar(segundo);
    procesador.esperarCola(ESPERA);

    verify(conversacion).recibir(segundo, canal);
    assertThat(salida.getOut())
        .contains("Falló el proceso del mensaje ext-1 de SIMULADO (IllegalStateException)")
        .doesNotContain("texto que no va al log")
        .doesNotContain(CHAT);
  }

  @Test
  void procesar_mensajesDelMismoChat_lleganEnElOrdenEnQueSeEncolaron() throws Exception {
    List<String> recibidos = new CopyOnWriteArrayList<>();
    doAnswer(
            invocacion -> {
              recibidos.add(invocacion.<MensajeEntrante>getArgument(0).idExterno());
              return null;
            })
        .when(conversacion)
        .recibir(any(), any());
    List<String> enviados = IntStream.range(0, 10).mapToObj(i -> "ext-" + i).toList();

    enviados.forEach(id -> procesador.encolar(mensaje(id, new Texto("hola"))));
    procesador.esperarCola(ESPERA);

    assertThat(recibidos).containsExactlyElementsOf(enviados);
  }

  @Test
  void procesar_boton_confirmaYDespuesEntregaLaEleccion() throws Exception {
    BotonElegido boton = new BotonElegido("SI", "cb-1");
    MensajeEntrante mensaje = mensaje("ext-1", boton);

    procesador.encolar(mensaje);
    procesador.esperarCola(ESPERA);

    InOrder orden = inOrder(canal, conversacion);
    orden.verify(canal).confirmarEleccion(boton);
    orden.verify(conversacion).recibir(mensaje, canal);
  }

  @Test
  void procesar_botonConConfirmacionQueFalla_entregaLaEleccionIgual(CapturedOutput salida)
      throws Exception {
    BotonElegido boton = new BotonElegido("SI", "cb-vencido");
    MensajeEntrante mensaje = mensaje("ext-1", boton);
    doThrow(new CanalNoDisponibleException(CanalReclamo.SIMULADO, "confirmarEleccion", 400))
        .when(canal)
        .confirmarEleccion(boton);

    procesador.encolar(mensaje);
    procesador.esperarCola(ESPERA);

    verify(conversacion).recibir(mensaje, canal);
    assertThat(salida.getOut())
        .contains("WARN")
        .contains("No se pudo confirmar la elección del mensaje ext-1");
  }

  @Test
  void procesar_noAdmitido_explicaQuePuedeMandarSinPasarPorLaConversacion() throws Exception {
    procesador.encolar(mensaje("ext-1", new NoAdmitido()));
    procesador.esperarCola(ESPERA);

    verify(canal).enviarTexto(CHAT, ProcesadorMensajes.NO_ADMITIDO);
    verify(conversacion, never()).recibir(any(), any());
  }

  @Test
  void procesar_llevaElIdDeCorrelacionDelPedido() throws Exception {
    AtomicReference<String> enElProceso = new AtomicReference<>();
    doAnswer(
            invocacion -> {
              enElProceso.set(MDC.get("idCorrelacion"));
              return null;
            })
        .when(conversacion)
        .recibir(any(), any());

    MDC.put("idCorrelacion", "pedido-abc12345");
    try {
      procesador.encolar(mensaje("ext-1", new Texto("hola")));
    } finally {
      MDC.remove("idCorrelacion");
    }
    procesador.esperarCola(ESPERA);

    assertThat(enElProceso).hasValue("pedido-abc12345");
  }

  @Test
  void encolar_colaLlena_rechaza() throws Exception {
    procesador.destroy();
    procesador = nuevoProcesador(1);
    CountDownLatch empezo = new CountDownLatch(1);
    CountDownLatch liberar = new CountDownLatch(1);
    doAnswer(
            invocacion -> {
              empezo.countDown();
              liberar.await(5, TimeUnit.SECONDS);
              return null;
            })
        .when(conversacion)
        .recibir(any(), any());

    procesador.encolar(mensaje("ext-1", new Texto("en proceso")));
    assertThat(empezo.await(5, TimeUnit.SECONDS)).isTrue();
    procesador.encolar(mensaje("ext-2", new Texto("en la cola")));
    try {
      assertThatThrownBy(() -> procesador.encolar(mensaje("ext-3", new Texto("no entra"))))
          .isInstanceOf(TaskRejectedException.class);
    } finally {
      liberar.countDown();
    }
  }

  @Test
  void encolar_apagado_rechaza() {
    procesador.destroy();

    assertThatThrownBy(() -> procesador.encolar(mensaje("ext-1", new Texto("tarde"))))
        .isInstanceOf(TaskRejectedException.class);
  }

  private ProcesadorMensajes nuevoProcesador(int colaMaxima) {
    return new ProcesadorMensajes(new CanalesMensajeria(List.of(canal)), conversacion, colaMaxima);
  }

  private static MensajeEntrante mensaje(String idExterno, ContenidoMensaje contenido) {
    return new MensajeEntrante(CanalReclamo.SIMULADO, CHAT, idExterno, Instant.EPOCH, contenido);
  }
}
