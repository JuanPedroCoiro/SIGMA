package com.ciemsa.sigma.reclamos.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.ciemsa.sigma.TestcontainersConfiguration;
import com.ciemsa.sigma.reclamos.domain.CanalReclamo;
import com.ciemsa.sigma.reclamos.infrastructure.MensajeRecibidoRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/** La limpieza borra las marcas de más de 2 días y deja las recientes (#183). */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class LimpiezaMensajesRecibidosServiceTest {

  private static final Instant AHORA = Instant.parse("2030-01-10T12:00:00Z");
  private static final Duration RETENCION = Duration.ofDays(2);

  @Autowired private MensajeRecibidoRepository recibidos;

  @Test
  void borrarViejos_borraLoDeMasDeDosDiasYDejaLoReciente() {
    String viejo = marcar(AHORA.minus(RETENCION).minusSeconds(1));
    String justo = marcar(AHORA.minus(RETENCION));
    String reciente = marcar(AHORA.minus(Duration.ofDays(1)));

    new LimpiezaMensajesRecibidosService(recibidos, Clock.fixed(AHORA, ZoneOffset.UTC), RETENCION)
        .borrarViejos();

    assertThat(recibidos.existsByCanalAndIdExterno(CanalReclamo.SIMULADO, viejo)).isFalse();
    assertThat(recibidos.existsByCanalAndIdExterno(CanalReclamo.SIMULADO, justo)).isTrue();
    assertThat(recibidos.existsByCanalAndIdExterno(CanalReclamo.SIMULADO, reciente)).isTrue();
  }

  private String marcar(Instant recibidoEn) {
    String id = UUID.randomUUID().toString();
    recibidos.registrarSiEsNuevo(CanalReclamo.SIMULADO.name(), id, recibidoEn);
    return id;
  }
}
