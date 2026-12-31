package com.ciemsa.sigma.reclamos.infrastructure.telegram;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ThreadLocalRandom;

/** Updates de Telegram inventados, de {@code test/resources/telegram}. */
public final class UpdatesDePrueba {

  private UpdatesDePrueba() {}

  public static String leer(String nombre) {
    try (InputStream entrada =
        UpdatesDePrueba.class.getResourceAsStream("/telegram/" + nombre + ".json")) {
      if (entrada == null) {
        throw new IllegalArgumentException("No existe el update de prueba " + nombre);
      }
      return new String(entrada.readAllBytes(), StandardCharsets.UTF_8);
    } catch (IOException ex) {
      throw new UncheckedIOException(ex);
    }
  }

  /** El update con un update_id nuevo, para que no cuente como repetido de otro test. */
  public static String conIdNuevo(String nombre) {
    long id = ThreadLocalRandom.current().nextLong(1_000_000_000L, Long.MAX_VALUE / 2);
    return leer(nombre).replaceFirst("\"update_id\": \\d+", "\"update_id\": " + id);
  }
}
