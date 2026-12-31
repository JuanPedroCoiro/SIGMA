package com.ciemsa.sigma.reclamos.application;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class MensajeCortesiaTest {

  @ParameterizedTest
  @ValueSource(
      strings = {
        "gracias",
        "¡Muchas gracias!",
        "ok",
        "Dale, buenísimo",
        "Listo 👍",
        "👍",
        "no gracias"
      })
  void es_cortesia(String texto) {
    assertThat(MensajeCortesia.es(texto)).isTrue();
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "gracias, hay otro roto en Ruta 8",
        "buenas tardes",
        "ok 5",
        "?",
        "hola",
        "el semáforo no anda"
      })
  void es_otraCosa(String texto) {
    assertThat(MensajeCortesia.es(texto)).isFalse();
  }
}
