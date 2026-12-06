package com.ciemsa.sigma.ot.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ColorMapaTest {

  @Test
  void sinFallas_esVerde() {
    assertThat(ColorMapa.de(0, 0, 0)).isEqualTo(ColorMapa.VERDE);
  }

  @Test
  void conUnaVencida_esRojo() {
    assertThat(ColorMapa.de(1, 0, 0)).isEqualTo(ColorMapa.ROJO);
  }

  @Test
  void conUnaEnPlazo_esAmarillo() {
    assertThat(ColorMapa.de(0, 1, 0)).isEqualTo(ColorMapa.AMARILLO);
  }

  @Test
  void soloEnEsperaDeTercero_esGris() {
    assertThat(ColorMapa.de(0, 0, 2)).isEqualTo(ColorMapa.GRIS);
  }

  @Test
  void vencidaGanaATodas() {
    assertThat(ColorMapa.de(1, 3, 2)).isEqualTo(ColorMapa.ROJO);
    assertThat(ColorMapa.de(1, 0, 2)).isEqualTo(ColorMapa.ROJO);
  }

  @Test
  void enPlazoGanaAEnEspera() {
    assertThat(ColorMapa.de(0, 1, 5)).isEqualTo(ColorMapa.AMARILLO);
  }
}
