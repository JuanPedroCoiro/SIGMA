package com.ciemsa.sigma.reclamos.infrastructure.ia;

import static org.assertj.core.api.Assertions.assertThat;

import com.ciemsa.sigma.reclamos.domain.ModeloIA;
import com.ciemsa.sigma.reclamos.infrastructure.ia.PropiedadesIa.Proveedor;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.convert.ApplicationConversionService;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import tools.jackson.databind.json.JsonMapper;

/**
 * Arranque con cada proveedor (#184): el real exige la clave, el modelo y los precios, y el error
 * nombra la variable sin mostrar la clave; con los otros no se pide nada.
 */
class IaConfigTest {

  private static final String CLAVE = "clave-ficticia-para-tests";

  private final ApplicationContextRunner app =
      new ApplicationContextRunner()
          .withInitializer(
              contexto ->
                  contexto
                      .getBeanFactory()
                      .setConversionService(ApplicationConversionService.getSharedInstance()))
          .withBean(JsonMapper.class, JsonMapper::new)
          .withUserConfiguration(IaConfig.class, ModeloIASimulado.class)
          .withPropertyValues("sigma.ia.timeout=8s", "sigma.ia.tope-mensual-usd=5");

  private final ApplicationContextRunner anthropic =
      app.withPropertyValues(
          "sigma.ia.proveedor=anthropic",
          "sigma.ia.clave=" + CLAVE,
          "sigma.ia.modelo=claude-haiku-5-5",
          "sigma.ia.precio-entrada-usd-por-millon=0.10",
          "sigma.ia.precio-salida-usd-por-millon=0.50");

  @Test
  void anthropicCompleto_creaSuAdaptador() {
    anthropic.run(
        contexto ->
            assertThat(contexto)
                .hasSingleBean(ModeloIA.class)
                .hasSingleBean(ModeloIAAnthropic.class));
  }

  @ParameterizedTest
  @CsvSource({"ninguno,0", "simulado,1"})
  void losOtros_noPidenClaveNiPrecios(String proveedor, int modelos) {
    app.withPropertyValues(
            "sigma.ia.proveedor=" + proveedor,
            "sigma.ia.clave=",
            "sigma.ia.precio-entrada-usd-por-millon=0",
            "sigma.ia.precio-salida-usd-por-millon=0")
        .run(
            contexto -> {
              assertThat(contexto).hasNotFailed().doesNotHaveBean(ModeloIAAnthropic.class);
              assertThat(contexto.getBeansOfType(ModeloIA.class)).hasSize(modelos);
            });
  }

  @ParameterizedTest
  @CsvSource({
    "sigma.ia.clave=,SIGMA_IA_CLAVE",
    "sigma.ia.clave=clave-ficticia con-espacio,SIGMA_IA_CLAVE",
    "sigma.ia.modelo=,SIGMA_IA_MODELO",
    "sigma.ia.precio-entrada-usd-por-millon=0,SIGMA_IA_PRECIO_ENTRADA",
    "sigma.ia.precio-salida-usd-por-millon=0,SIGMA_IA_PRECIO_SALIDA"
  })
  void anthropicIncompleto_noArrancaYNombraLaVariable(String propiedad, String variable) {
    anthropic
        .withPropertyValues(propiedad)
        .run(
            contexto -> {
              assertThat(contexto).hasFailed();
              StringWriter impreso = new StringWriter();
              contexto.getStartupFailure().printStackTrace(new PrintWriter(impreso));
              assertThat(impreso.toString()).contains(variable).doesNotContain("clave-ficticia");
            });
  }

  @Test
  void toString_sinLaClave() {
    PropiedadesIa propiedades =
        new PropiedadesIa(
            Proveedor.ANTHROPIC,
            Duration.ofSeconds(8),
            BigDecimal.TEN,
            BigDecimal.ONE,
            BigDecimal.ONE,
            CLAVE,
            "claude-haiku-5-5");

    assertThat(propiedades.toString()).contains("claude-haiku-5-5").doesNotContain(CLAVE);
  }
}
