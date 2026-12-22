package com.ciemsa.sigma.reclamos.infrastructure.telegram;

import java.net.URI;
import java.time.Duration;
import java.util.regex.Pattern;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuración del bot de Telegram (#183), por variables de entorno. Solo se carga con {@code
 * sigma.canales.telegram.habilitado=true}; entonces el token y el secreto son obligatorios y la app
 * no arranca sin ellos, con un error que nombra la variable que falta. Ningún mensaje de error ni
 * {@link #toString()} muestra el token o el secreto.
 */
@ConfigurationProperties("sigma.canales.telegram")
public record PropiedadesTelegram(
    String token, String secreto, URI urlApi, Duration timeoutConexion, Duration timeoutLectura) {

  /** El formato del token de BotFather: el id del bot, dos puntos y la clave. */
  private static final Pattern TOKEN = Pattern.compile("\\d+:[A-Za-z0-9_-]+");

  /** Lo que Telegram acepta como secret_token del webhook. */
  private static final Pattern SECRETO = Pattern.compile("[A-Za-z0-9_-]{1,256}");

  public PropiedadesTelegram {
    if (token == null || token.isBlank()) {
      throw falta("SIGMA_TELEGRAM_TOKEN", "sigma.canales.telegram.token", "el token del bot");
    }
    if (!TOKEN.matcher(token).matches()) {
      throw new IllegalStateException(
          "SIGMA_TELEGRAM_TOKEN (sigma.canales.telegram.token) no tiene el formato del token de"
              + " un bot de Telegram (número, dos puntos y la clave).");
    }
    if (secreto == null || secreto.isBlank()) {
      throw falta(
          "SIGMA_TELEGRAM_SECRETO",
          "sigma.canales.telegram.secreto",
          "el secreto que Telegram manda en cada pedido al webhook");
    }
    if (!SECRETO.matcher(secreto).matches()) {
      throw new IllegalStateException(
          "SIGMA_TELEGRAM_SECRETO (sigma.canales.telegram.secreto) tiene que tener entre 1 y 256"
              + " letras, números, guiones o guiones bajos.");
    }
    if (urlApi == null) {
      urlApi = URI.create("https://api.telegram.org");
    }
    if (timeoutConexion == null) {
      timeoutConexion = Duration.ofSeconds(5);
    }
    if (timeoutLectura == null) {
      timeoutLectura = Duration.ofSeconds(10);
    }
  }

  private static IllegalStateException falta(String variable, String propiedad, String que) {
    return new IllegalStateException(
        "Telegram está habilitado pero falta " + variable + " (" + propiedad + "): " + que + ".");
  }

  /** Sin el token ni el secreto. */
  @Override
  public String toString() {
    return "PropiedadesTelegram[urlApi=%s, timeoutConexion=%s, timeoutLectura=%s]"
        .formatted(urlApi, timeoutConexion, timeoutLectura);
  }
}
