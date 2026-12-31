package com.ciemsa.sigma.reclamos.infrastructure.telegram;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.stereotype.Component;

/**
 * Controla el header X-Telegram-Bot-Api-Secret-Token contra el secreto configurado (#183). Compara
 * los SHA-256 de los dos con {@link MessageDigest#isEqual}, que tarda lo mismo sin importar dónde
 * difieren: así el tiempo de respuesta no revela ni el contenido ni el largo del secreto.
 */
@Component
@ConditionalOnBooleanProperty("sigma.canales.telegram.habilitado")
public class VerificadorSecretoTelegram {

  public static final String HEADER = "X-Telegram-Bot-Api-Secret-Token";

  private final byte[] huella;

  public VerificadorSecretoTelegram(PropiedadesTelegram propiedades) {
    this.huella = sha256(propiedades.secreto());
  }

  public boolean esValido(String recibido) {
    return recibido != null && MessageDigest.isEqual(huella, sha256(recibido));
  }

  private static byte[] sha256(String valor) {
    try {
      return MessageDigest.getInstance("SHA-256").digest(valor.getBytes(StandardCharsets.UTF_8));
    } catch (NoSuchAlgorithmException ex) {
      throw new IllegalStateException("La JVM no tiene SHA-256", ex);
    }
  }
}
