package com.ciemsa.sigma.reclamos.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import com.ciemsa.sigma.reclamos.domain.CanalReclamo;
import com.ciemsa.sigma.reclamos.infrastructure.simulado.CanalSimulado;
import java.time.Clock;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.util.unit.DataSize;

/** El aviso de la conversión (#187), sin base ni Spring. */
class AvisoConversionListenerTest {

  private final CanalSimulado canal =
      new CanalSimulado(Clock.systemUTC(), DataSize.ofMegabytes(10));
  private final ProcesadorMensajes procesador = mock(ProcesadorMensajes.class);
  private final AvisoConversionListener listener =
      new AvisoConversionListener(
          new CanalesMensajeria(List.of(canal)), new EnvioRespuestas(), procesador);

  @Test
  void canalHabilitado_leAvisaALaPersona() {
    doAnswer(
            llamada -> {
              llamada.<Runnable>getArgument(2).run();
              return null;
            })
        .when(procesador)
        .encolarTarea(any(), any(), any());

    listener.avisar(aviso(CanalReclamo.SIMULADO));

    assertThat(canal.respuestas("chat-aviso"))
        .extracting(CanalSimulado.Respuesta::texto)
        .containsExactly("Tu reclamo REC-0001 generó el incidente INC-0002.");
  }

  @Test
  void canalDeshabilitado_noEncolaNada() {
    listener.avisar(aviso(CanalReclamo.TELEGRAM));

    verifyNoInteractions(procesador);
  }

  private static AvisoConversion aviso(CanalReclamo canalReclamo) {
    return new AvisoConversion(canalReclamo, "chat-aviso", 1L, "REC-0001", "INC-0002");
  }
}
