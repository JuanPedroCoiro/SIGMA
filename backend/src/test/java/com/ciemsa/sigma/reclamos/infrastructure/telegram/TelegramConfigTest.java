package com.ciemsa.sigma.reclamos.infrastructure.telegram;

import static com.ciemsa.sigma.reclamos.infrastructure.telegram.CanalTelegramTest.TOKEN;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ciemsa.sigma.reclamos.domain.CanalNoDisponibleException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.convert.ApplicationConversionService;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/**
 * Arranque con y sin Telegram (#183): apagado no hay nada; prendido, el token y el secreto son
 * obligatorios y el error nombra la variable sin mostrar su valor. Y los timeouts se aplican.
 */
class TelegramConfigTest {

  private static final String SECRETO = "secreto-de-prueba_1";

  private final ApplicationContextRunner runner =
      new ApplicationContextRunner()
          .withInitializer(
              contexto ->
                  contexto
                      .getBeanFactory()
                      .setConversionService(ApplicationConversionService.getSharedInstance()))
          .withUserConfiguration(TelegramConfig.class)
          .withPropertyValues("sigma.canales.foto-tamanio-maximo=10MB");

  @Test
  void apagado_arrancaSinBeansDeTelegram() {
    runner.run(
        contexto -> {
          assertThat(contexto).hasNotFailed();
          assertThat(contexto).doesNotHaveBean(CanalTelegram.class);
          assertThat(contexto).doesNotHaveBean(PropiedadesTelegram.class);
        });
  }

  @Test
  void prendidoConTokenYSecreto_creaElCanal() {
    runner
        .withPropertyValues(
            "sigma.canales.telegram.habilitado=true",
            "sigma.canales.telegram.token=" + TOKEN,
            "sigma.canales.telegram.secreto=" + SECRETO)
        .run(contexto -> assertThat(contexto).hasSingleBean(CanalTelegram.class));
  }

  @Test
  void prendidoSinToken_noArrancaYNombraLaVariable() {
    runner
        .withPropertyValues(
            "sigma.canales.telegram.habilitado=true", "sigma.canales.telegram.secreto=" + SECRETO)
        .run(
            contexto ->
                assertThat(errorDeArranque(contexto.getStartupFailure()))
                    .contains("SIGMA_TELEGRAM_TOKEN")
                    .doesNotContain(SECRETO));
  }

  @Test
  void prendidoSinSecreto_noArrancaYNombraLaVariable() {
    runner
        .withPropertyValues(
            "sigma.canales.telegram.habilitado=true", "sigma.canales.telegram.token=" + TOKEN)
        .run(
            contexto ->
                assertThat(errorDeArranque(contexto.getStartupFailure()))
                    .contains("SIGMA_TELEGRAM_SECRETO")
                    .doesNotContain(TOKEN));
  }

  @Test
  void secretoInvalido_noArrancaYNoMuestraElValor() {
    runner
        .withPropertyValues(
            "sigma.canales.telegram.habilitado=true",
            "sigma.canales.telegram.token=" + TOKEN,
            "sigma.canales.telegram.secreto=con espacios y ñ")
        .run(
            contexto ->
                assertThat(errorDeArranque(contexto.getStartupFailure()))
                    .contains("SIGMA_TELEGRAM_SECRETO")
                    .doesNotContain("con espacios"));
  }

  @Test
  void tokenConFormatoInvalido_noArrancaYNoMuestraElValor() {
    runner
        .withPropertyValues(
            "sigma.canales.telegram.habilitado=true",
            "sigma.canales.telegram.token=token/raro",
            "sigma.canales.telegram.secreto=" + SECRETO)
        .run(
            contexto ->
                assertThat(errorDeArranque(contexto.getStartupFailure()))
                    .contains("SIGMA_TELEGRAM_TOKEN")
                    .doesNotContain("token/raro"));
  }

  @Test
  void toString_sinTokenNiSecreto() {
    PropiedadesTelegram propiedades = new PropiedadesTelegram(TOKEN, SECRETO, null, null, null);

    assertThat(propiedades.toString()).doesNotContain(TOKEN).doesNotContain(SECRETO);
    assertThat(propiedades.urlApi()).hasToString("https://api.telegram.org");
  }

  /**
   * Un servidor que acepta la conexión y nunca responde: el timeout de lectura corta el pedido y la
   * falla no muestra el token.
   */
  @Test
  void timeoutDeLectura_cortaElPedido() throws Exception {
    try (ServerSocket mudo = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
      PropiedadesTelegram propiedades =
          new PropiedadesTelegram(
              TOKEN,
              SECRETO,
              URI.create("http://127.0.0.1:" + mudo.getLocalPort()),
              Duration.ofSeconds(1),
              Duration.ofMillis(300));
      ClienteTelegram cliente =
          new ClienteTelegram(TelegramConfig.builder(propiedades), propiedades.token());

      assertThatThrownBy(() -> cliente.answerCallbackQuery("cb-1"))
          .isInstanceOfSatisfying(
              CanalNoDisponibleException.class,
              ex -> {
                assertThat(ex.getStatus()).isNull();
                assertSinTokenNiPuerto(ex);
              });
    }
  }

  private static void assertSinTokenNiPuerto(CanalNoDisponibleException ex) {
    StringWriter impreso = new StringWriter();
    ex.printStackTrace(new PrintWriter(impreso));
    assertThat(impreso.toString()).doesNotContain(TOKEN).doesNotContain("127.0.0.1");
    assertThat(ex.getCause()).isNull();
  }

  /** Toda la cadena de causas impresa, como la vería quien lee el log del arranque. */
  private static String errorDeArranque(Throwable falla) {
    assertThat(falla).isNotNull();
    StringWriter impreso = new StringWriter();
    falla.printStackTrace(new PrintWriter(impreso));
    return impreso.toString();
  }
}
