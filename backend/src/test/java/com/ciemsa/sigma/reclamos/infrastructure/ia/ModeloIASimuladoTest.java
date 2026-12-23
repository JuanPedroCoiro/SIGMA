package com.ciemsa.sigma.reclamos.infrastructure.ia;

import static org.assertj.core.api.Assertions.assertThat;

import com.ciemsa.sigma.reclamos.domain.ConsultaModelo;
import com.ciemsa.sigma.reclamos.domain.RespuestaModelo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class ModeloIASimuladoTest {

  private final JsonMapper json = new JsonMapper();
  private final ModeloIASimulado modelo = new ModeloIASimulado(json);

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      nullValues = "-",
      value = {
        "no anda el semáforo de Ruta 9 km 26|Ruta 9 km 26|-|true",
        "Ruta 5 y 48, está apagado|Ruta 5 y 48|-|true",
        "el DEV-004|DEV-004|-|false",
        "titila en avenida Italia y Comercio|-|avenida Italia y Comercio|true",
        "hola|-|-|false"
      })
  void interpretar(String texto, String instalacion, String direccion, boolean quePaso) {
    JsonNode datos = json.readTree(modelo.interpretar(new ConsultaModelo(texto, null)).json());

    assertThat(datos.path("instalacion").asString(null)).isEqualTo(instalacion);
    assertThat(datos.path("direccion").asString(null)).isEqualTo(direccion);
    assertThat(datos.path("quePaso").isString()).isEqualTo(quePaso);
  }

  @Test
  void interpretar_mismoTexto_mismaRespuesta() {
    ConsultaModelo consulta = new ConsultaModelo("no anda el DEV-004", null);

    RespuestaModelo primera = modelo.interpretar(consulta);

    assertThat(modelo.interpretar(consulta)).isEqualTo(primera);
    assertThat(primera.tokensEntrada()).isEqualTo(5);
  }

  // --- Configuración: un error no deja arrancar ---

  @EnableConfigurationProperties(PropiedadesIa.class)
  static class Config {}

  private final ApplicationContextRunner app =
      new ApplicationContextRunner()
          .withUserConfiguration(Config.class)
          .withPropertyValues(
              "sigma.ia.proveedor=ninguno",
              "sigma.ia.timeout=8s",
              "sigma.ia.tope-mensual-usd=5",
              "sigma.ia.precio-entrada-usd-por-millon=0",
              "sigma.ia.precio-salida-usd-por-millon=0");

  @Test
  void propiedades_validas_arranca() {
    app.run(contexto -> assertThat(contexto).hasNotFailed());
  }

  @ParameterizedTest
  @CsvSource({
    "sigma.ia.proveedor=simuladoo",
    "sigma.ia.proveedor=",
    "sigma.ia.timeout=0s",
    "sigma.ia.tope-mensual-usd=-1",
    "sigma.ia.precio-salida-usd-por-millon=-0.5"
  })
  void propiedades_invalidas_noArranca(String propiedad) {
    app.withPropertyValues(propiedad).run(contexto -> assertThat(contexto).hasFailed());
  }
}
