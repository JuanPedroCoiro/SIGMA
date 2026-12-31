package com.ciemsa.sigma.reclamos.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.ciemsa.sigma.TestcontainersConfiguration;
import com.ciemsa.sigma.reclamos.domain.CanalReclamo;
import com.ciemsa.sigma.reclamos.infrastructure.simulado.CanalSimulado;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.support.TransactionTemplate;

/** El aviso de la conversión (#187) sale con el commit; sin él, no. No escribe en la base. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = "sigma.canales.simulado.habilitado=true")
class AvisoConversionTest {

  @Autowired private ApplicationEventPublisher eventos;
  @Autowired private TransactionTemplate transaccion;
  @Autowired private ProcesadorMensajes procesador;
  @Autowired private CanalSimulado canal;

  @Test
  void conCommit_avisa() throws Exception {
    transaccion.executeWithoutResult(estado -> eventos.publishEvent(aviso("chat-commit")));
    procesador.esperarCola(Duration.ofSeconds(5));

    assertThat(canal.respuestas("chat-commit"))
        .extracting(CanalSimulado.Respuesta::texto)
        .containsExactly("Tu reclamo REC-0001 generó el incidente INC-0002.");
  }

  @Test
  void conRollback_noAvisa() throws Exception {
    transaccion.executeWithoutResult(
        estado -> {
          eventos.publishEvent(aviso("chat-rollback"));
          estado.setRollbackOnly();
        });
    procesador.esperarCola(Duration.ofSeconds(5));

    assertThat(canal.respuestas("chat-rollback")).isEmpty();
  }

  private static AvisoConversion aviso(String idChat) {
    return new AvisoConversion(CanalReclamo.SIMULADO, idChat, 1L, "REC-0001", "INC-0002");
  }
}
