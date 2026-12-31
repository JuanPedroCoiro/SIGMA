package com.ciemsa.sigma.reclamos.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.ciemsa.sigma.TestcontainersConfiguration;
import com.ciemsa.sigma.reclamos.domain.CanalReclamo;
import com.ciemsa.sigma.reclamos.domain.EstadoReclamo;
import com.ciemsa.sigma.reclamos.domain.Reclamo;
import com.ciemsa.sigma.reclamos.infrastructure.ReclamoRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.transaction.annotation.Transactional;

/** La tarea abandona solo las conversaciones que cumplieron 30 minutos sin mensajes (CU-23 *a). */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@Transactional
class AbandonoReclamosServiceTest {

  private static final Instant AHORA = Instant.parse("2026-12-19T13:00:00Z");

  @TestConfiguration
  static class RelojFijo {
    @Bean
    @Primary
    Clock relojFijo() {
      return Clock.fixed(AHORA, ZoneOffset.UTC);
    }
  }

  @Autowired private AbandonoReclamosService servicio;
  @Autowired private ReclamoRepository reclamos;

  @Test
  void abandonarInactivos_soloLosQueCumplieronElPlazo() {
    Reclamo vencido =
        reclamos.save(
            Reclamo.iniciar(CanalReclamo.TELEGRAM, "ab-1", AHORA.minus(Duration.ofMinutes(30))));
    Reclamo activo =
        reclamos.save(
            Reclamo.iniciar(CanalReclamo.TELEGRAM, "ab-2", AHORA.minus(Duration.ofMinutes(29))));

    servicio.abandonarInactivos();

    assertThat(vencido.getEstado()).isEqualTo(EstadoReclamo.ABANDONADO);
    assertThat(activo.getEstado()).isEqualTo(EstadoReclamo.EN_CONVERSACION);
  }

  @Test
  void abandonarInactivos_dosVeces_noFallaConLosYaAbandonados() {
    Reclamo vencido =
        reclamos.save(
            Reclamo.iniciar(CanalReclamo.SIMULADO, "ab-3", AHORA.minus(Duration.ofHours(2))));

    servicio.abandonarInactivos();
    servicio.abandonarInactivos();

    assertThat(vencido.getEstado()).isEqualTo(EstadoReclamo.ABANDONADO);
  }
}
