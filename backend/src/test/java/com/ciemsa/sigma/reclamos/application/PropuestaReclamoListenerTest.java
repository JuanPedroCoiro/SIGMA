package com.ciemsa.sigma.reclamos.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.ciemsa.sigma.reclamos.domain.CanalReclamo;
import com.ciemsa.sigma.reclamos.domain.ReclamoRecibido;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.core.task.TaskRejectedException;

/** Cuándo se encola la propuesta de la IA (#185), sin base ni Spring. */
@ExtendWith(OutputCaptureExtension.class)
class PropuestaReclamoListenerTest {

  private static final ReclamoRecibido RECIBIDO =
      new ReclamoRecibido(7L, CanalReclamo.SIMULADO, Instant.parse("2026-12-27T13:00:00Z"));

  private final ClienteModelo modelo = mock(ClienteModelo.class);
  private final PropuestaReclamoService propuestas = mock(PropuestaReclamoService.class);
  private final ProcesadorMensajes procesador = mock(ProcesadorMensajes.class);
  private final PropuestaReclamoListener listener =
      new PropuestaReclamoListener(modelo, propuestas, procesador);

  @Test
  void conModelo_seEncola() {
    when(modelo.disponible()).thenReturn(true);
    doAnswer(
            llamada -> {
              verifyNoInteractions(propuestas); // hasta que corre la tarea, nada
              llamada.<Runnable>getArgument(2).run();
              return null;
            })
        .when(procesador)
        .encolarTarea(eq(7L), any(), any());

    listener.proponer(RECIBIDO);

    verify(propuestas).proponer(7L);
  }

  @Test
  void sinModelo_noEncolaNada() {
    listener.proponer(RECIBIDO);

    verifyNoInteractions(procesador, propuestas);
  }

  @Test
  void colaLlena_quedaSinPropuestaYNoFalla(CapturedOutput salida) {
    when(modelo.disponible()).thenReturn(true);
    doThrow(new TaskRejectedException("llena")).when(procesador).encolarTarea(any(), any(), any());

    listener.proponer(RECIBIDO);

    assertThat(salida.getOut()).contains("WARN").contains("El reclamo 7 queda sin propuesta");
    verifyNoInteractions(propuestas);
  }
}
