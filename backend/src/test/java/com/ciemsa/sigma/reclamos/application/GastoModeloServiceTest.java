package com.ciemsa.sigma.reclamos.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.ciemsa.sigma.reclamos.PruebaConversacion;
import com.ciemsa.sigma.reclamos.domain.UsoModeloIa;
import com.ciemsa.sigma.reclamos.infrastructure.UsoModeloIaRepository;
import com.ciemsa.sigma.reclamos.infrastructure.ia.PropiedadesIa;
import com.ciemsa.sigma.reclamos.infrastructure.ia.PropiedadesIa.Proveedor;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** Tope de gasto contra PostgreSQL (#184): suma, corte, un solo aviso y cambio de mes. */
@ExtendWith(OutputCaptureExtension.class)
class GastoModeloServiceTest extends PruebaConversacion {

  private static final LocalDate DICIEMBRE = LocalDate.of(2026, 12, 1);
  private static final String AVISO = "Se llegó al tope de gasto";

  @Autowired private UsoModeloIaRepository usos;
  @Autowired private ZoneId zona;

  private GastoModeloService gasto;

  @BeforeEach
  void sinUso() {
    usos.deleteAll();
    gasto = conTope("10");
  }

  @Test
  void registrar_sumaLlamadasTokensYCosto() {
    gasto.registrar(1_000_000, 500_000); // 2 + 4
    gasto.registrar(1, 0); // 0,000002
    gasto.registrar(0, 0); // una que falló

    UsoModeloIa uso = usos.findByMes(DICIEMBRE).orElseThrow();
    assertThat(uso.getLlamadas()).isEqualTo(3);
    assertThat(uso.getTokensEntrada()).isEqualTo(1_000_001);
    assertThat(uso.getTokensSalida()).isEqualTo(500_000);
    assertThat(uso.getCostoUsd()).isEqualByComparingTo("6.000002");
  }

  @Test
  void quedaMargen_hastaLlegarAlTope_avisaUnaSolaVez(CapturedOutput salida) {
    assertThat(gasto.quedaMargen()).isTrue();
    gasto.registrar(4_999_999, 0);
    assertThat(gasto.quedaMargen()).isTrue();
    gasto.registrar(1, 0);

    assertThat(gasto.quedaMargen()).isFalse();
    assertThat(gasto.quedaMargen()).isFalse();
    // Otra instancia, o la misma después de reiniciar
    assertThat(conTope("10").quedaMargen()).isFalse();

    assertThat(salida.getOut()).containsOnlyOnce(AVISO);
  }

  @Test
  void quedaMargen_conTopeCero_nunca() {
    assertThat(conTope("0").quedaMargen()).isFalse();
  }

  /** El mes cambia a la medianoche de Montevideo (03:00 UTC), no a la de UTC. */
  @Test
  void quedaMargen_mesNuevoEnMontevideo_empiezaDeCero() {
    reloj.fijar(Instant.parse("2027-01-01T02:59:59Z"));
    gasto.registrar(5_000_000, 0);
    assertThat(gasto.quedaMargen()).isFalse();

    reloj.fijar(Instant.parse("2027-01-01T03:00:00Z"));
    assertThat(gasto.quedaMargen()).isTrue();
    gasto.registrar(1, 1);

    assertThat(usos.findAll())
        .extracting(UsoModeloIa::getMes)
        .containsExactlyInAnyOrder(DICIEMBRE, LocalDate.of(2027, 1, 1));
  }

  private GastoModeloService conTope(String tope) {
    PropiedadesIa propiedades =
        new PropiedadesIa(
            Proveedor.SIMULADO,
            Duration.ofSeconds(8),
            new BigDecimal(tope),
            new BigDecimal("2"),
            new BigDecimal("8"),
            null,
            null);
    return new GastoModeloService(usos, propiedades, reloj, zona);
  }
}
