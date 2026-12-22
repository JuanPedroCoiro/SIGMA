package com.ciemsa.sigma.reclamos.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.ciemsa.sigma.TestcontainersConfiguration;
import com.ciemsa.sigma.reclamos.domain.CanalReclamo;
import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje.Texto;
import com.ciemsa.sigma.reclamos.domain.MensajeEntrante;
import com.ciemsa.sigma.reclamos.infrastructure.MensajeRecibidoRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.task.TaskRejectedException;

/**
 * Repetidos contra PostgreSQL (#183): la marca va en la base, así sobrevive a un reinicio, y dos
 * pedidos simultáneos con el mismo id encolan uno solo. Sin @Transactional: cada marca se confirma
 * en su propia transacción, como en producción.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class RecepcionMensajesServiceTest {

  @Autowired private MensajeRecibidoRepository recibidos;
  @Autowired private Clock clock;

  private ProcesadorMensajes procesador;
  private RecepcionMensajesService recepcion;

  @BeforeEach
  void setUp() {
    procesador = mock(ProcesadorMensajes.class);
    recepcion = new RecepcionMensajesService(recibidos, procesador, clock);
  }

  @Test
  void aceptar_nuevo_loMarcaYLoEncola() {
    MensajeEntrante mensaje = mensaje(UUID.randomUUID().toString());

    assertThat(recepcion.aceptar(mensaje)).isTrue();

    verify(procesador).encolar(mensaje);
    assertThat(recibidos.existsByCanalAndIdExterno(CanalReclamo.SIMULADO, mensaje.idExterno()))
        .isTrue();
  }

  @Test
  void aceptar_repetido_noLoEncolaDeNuevo() {
    MensajeEntrante mensaje = mensaje(UUID.randomUUID().toString());

    assertThat(recepcion.aceptar(mensaje)).isTrue();
    assertThat(recepcion.aceptar(mensaje)).isFalse();

    verify(procesador, times(1)).encolar(any());
  }

  @Test
  void aceptar_mismoIdEnOtroCanal_esOtroMensaje() {
    String id = UUID.randomUUID().toString();

    assertThat(recepcion.aceptar(mensaje(id))).isTrue();
    assertThat(
            recepcion.aceptar(
                new MensajeEntrante(
                    CanalReclamo.TELEGRAM, "chat", id, Instant.EPOCH, new Texto("hola"))))
        .isTrue();
  }

  @Test
  void aceptar_dosPedidosSimultaneos_soloUnoSeEncolaYHayUnaSolaMarca() throws Exception {
    MensajeEntrante mensaje = mensaje(UUID.randomUUID().toString());
    CountDownLatch largada = new CountDownLatch(1);
    Callable<Boolean> aceptar =
        () -> {
          largada.await();
          return recepcion.aceptar(mensaje);
        };
    ExecutorService hilos = Executors.newFixedThreadPool(2);
    try {
      Future<Boolean> uno = hilos.submit(aceptar);
      Future<Boolean> otro = hilos.submit(aceptar);
      largada.countDown();

      assertThat(List.of(uno.get(10, TimeUnit.SECONDS), otro.get(10, TimeUnit.SECONDS)))
          .containsExactlyInAnyOrder(true, false);
    } finally {
      hilos.shutdownNow();
    }
    verify(procesador, times(1)).encolar(mensaje);
    assertThat(recibidos.countByCanalAndIdExterno(CanalReclamo.SIMULADO, mensaje.idExterno()))
        .isEqualTo(1);
  }

  @Test
  void aceptar_colaLlenaOApagandose_borraLaMarcaYLanza503() {
    MensajeEntrante mensaje = mensaje(UUID.randomUUID().toString());
    doThrow(new TaskRejectedException("cola llena")).when(procesador).encolar(mensaje);

    assertThatThrownBy(() -> recepcion.aceptar(mensaje)).isInstanceOf(CanalSaturadoException.class);

    assertThat(recibidos.existsByCanalAndIdExterno(CanalReclamo.SIMULADO, mensaje.idExterno()))
        .isFalse();
  }

  private static MensajeEntrante mensaje(String idExterno) {
    return new MensajeEntrante(
        CanalReclamo.SIMULADO, "chat-1", idExterno, Instant.EPOCH, new Texto("hola"));
  }
}
