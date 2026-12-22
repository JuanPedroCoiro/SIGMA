package com.ciemsa.sigma.reclamos.api;

import com.ciemsa.sigma.reclamos.application.EntradaTelegramService;
import com.ciemsa.sigma.reclamos.infrastructure.telegram.VerificadorSecretoTelegram;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/**
 * Webhook de Telegram (#183, RF-31). Es la única ruta sin sesión ni CSRF: la autentica el header
 * secreto, que se controla antes de leer el cuerpo. Responde 200 enseguida, también con un update
 * que no entiende (si no, Telegram lo reintenta); el mensaje se procesa aparte.
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@ConditionalOnBooleanProperty("sigma.canales.telegram.habilitado")
public class WebhookTelegramController {

  public static final String RUTA = "/api/v1/canales/telegram/webhook";

  /** Un update real ocupa unos pocos KB: lo que pase de 1 MB no es un mensaje de una persona. */
  static final int TAMANIO_MAXIMO = 1024 * 1024;

  private final EntradaTelegramService entrada;

  @PostMapping(RUTA)
  public ResponseEntity<Void> recibir(
      @RequestHeader(name = VerificadorSecretoTelegram.HEADER, required = false) String secreto,
      HttpServletRequest pedido)
      throws IOException {
    entrada.verificarSecreto(secreto);
    byte[] cuerpo;
    try (InputStream entradaCuerpo = pedido.getInputStream()) {
      cuerpo = entradaCuerpo.readNBytes(TAMANIO_MAXIMO + 1);
    }
    if (cuerpo.length > TAMANIO_MAXIMO) {
      log.warn("Update de Telegram de más de 1 MB: se descarta sin procesarlo");
      return ResponseEntity.ok().build();
    }
    entrada.recibir(new String(cuerpo, StandardCharsets.UTF_8));
    return ResponseEntity.ok().build();
  }
}
