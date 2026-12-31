package com.ciemsa.sigma.reclamos.infrastructure.telegram;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class VerificadorSecretoTelegramTest {

  private final VerificadorSecretoTelegram verificador =
      new VerificadorSecretoTelegram(
          new PropiedadesTelegram(CanalTelegramTest.TOKEN, "secreto-de-prueba", null, null, null));

  @Test
  void igual_esValido() {
    assertThat(verificador.esValido("secreto-de-prueba")).isTrue();
  }

  @Test
  void distinto_noEsValido() {
    assertThat(verificador.esValido("secreto-de-pruebX")).isFalse();
  }

  @Test
  void deOtroLargo_noEsValido() {
    assertThat(verificador.esValido("secreto")).isFalse();
    assertThat(verificador.esValido("secreto-de-prueba-y-algo-mas")).isFalse();
  }

  @Test
  void vacioONulo_noEsValido() {
    assertThat(verificador.esValido("")).isFalse();
    assertThat(verificador.esValido(null)).isFalse();
  }
}
