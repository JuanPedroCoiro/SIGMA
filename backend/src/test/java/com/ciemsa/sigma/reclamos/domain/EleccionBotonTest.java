package com.ciemsa.sigma.reclamos.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

class EleccionBotonTest {

  private static final long ID_GRANDE = 999_999_999_999_999_999L;

  /** El tope del callback_data de Telegram. */
  private static final int BYTES_MAXIMOS = 64;

  @ParameterizedTest
  @EnumSource(AccionBoton.class)
  void valor_seLeeIgualYEntraEnElTope(AccionBoton accion) {
    Long idInstalacion = accion == AccionBoton.INSTALACION ? ID_GRANDE : null;
    EleccionBoton eleccion = new EleccionBoton(ID_GRANDE, 999_999_999, accion, idInstalacion);

    assertThat(eleccion.valor().getBytes(StandardCharsets.UTF_8))
        .hasSizeLessThanOrEqualTo(BYTES_MAXIMOS);
    assertThat(EleccionBoton.leer(eleccion.valor())).contains(eleccion);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "SI",
        "5:1",
        "5:1:OTRA_COSA",
        "5:1:INSTALACION",
        "5:1:ENVIAR:9",
        "-5:1:ENVIAR",
        "5:1:ENVIAR ",
        "9999999999999999999999:1:ENVIAR"
      })
  void leer_loQueNoArmoSigma_vacio(String valor) {
    assertThat(EleccionBoton.leer(valor)).isEmpty();
  }

  @Test
  void valor_llevaSoloIds() {
    assertThat(new EleccionBoton(5L, 2, AccionBoton.INSTALACION, 57L).valor())
        .isEqualTo("5:2:INSTALACION:57");
  }
}
