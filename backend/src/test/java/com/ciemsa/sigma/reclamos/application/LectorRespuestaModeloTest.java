package com.ciemsa.sigma.reclamos.application;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;

class LectorRespuestaModeloTest {

  private final LectorRespuestaModelo lector = new LectorRespuestaModelo(new JsonMapper());

  @Test
  void leer_losTresCampos() {
    assertThat(
            lector.leer(
                "{\"instalacion\":\" Ruta 5 y 48 \",\"direccion\":null,\"quePaso\":\"no anda\"}"))
        .contains(new DatosInterpretados("Ruta 5 y 48", null, "no anda"));
  }

  @Test
  void leer_camposQueFaltanOVacios_sonNull() {
    assertThat(lector.leer("{\"instalacion\":\"  \"}")).contains(DatosInterpretados.NADA);
    assertThat(lector.leer("{}")).contains(DatosInterpretados.NADA);
  }

  @ParameterizedTest
  @NullSource
  @ValueSource(
      strings = {
        "",
        "Es el semáforo de Ruta 5",
        "[]",
        "null",
        "\"Ruta 5\"",
        "{\"instalacion\":5}",
        "{\"quePaso\":{\"texto\":\"no anda\"}}",
        "{\"instalacion\":\"Ruta 5\",\"confirmar\":true}",
        "{\"idInstalacion\":57}",
        "{\"instalacion\":\"Ruta 5\""
      })
  void leer_loQueNoCumple_vacio(String respuesta) {
    assertThat(lector.leer(respuesta)).isEmpty();
  }

  @Test
  void leerPropuesta_losDosCampos() {
    assertThat(lector.leerPropuesta("{\"categoria\":\" Otra \",\"codigoInstalacion\":\"A-1\"}"))
        .contains(new PropuestaModelo("Otra", "A-1"));
    assertThat(lector.leerPropuesta("{\"categoria\":null}"))
        .contains(new PropuestaModelo(null, null));
  }

  @ParameterizedTest
  @NullSource
  @ValueSource(
      strings = {
        "",
        "Otra",
        "[]",
        "{\"categoria\":3}",
        "{\"categoria\":[\"Otra\"]}",
        "{\"categoria\":\"Otra\",\"aplicar\":true}",
        "{\"categoria\":\"Otra\",\"instalacion\":\"A-1\"}",
        "{\"categoria\":\"Otra\""
      })
  void leerPropuesta_loQueNoCumple_vacio(String respuesta) {
    assertThat(lector.leerPropuesta(respuesta)).isEmpty();
  }

  @Test
  void leer_masLargoDeLoAdmitido_vacio() {
    assertThat(lector.leer("{\"instalacion\":\"" + "a".repeat(201) + "\"}")).isEmpty();
  }
}
