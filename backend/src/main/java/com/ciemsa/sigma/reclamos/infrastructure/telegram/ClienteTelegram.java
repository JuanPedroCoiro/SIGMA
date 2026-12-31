package com.ciemsa.sigma.reclamos.infrastructure.telegram;

import com.ciemsa.sigma.reclamos.domain.CanalNoDisponibleException;
import com.ciemsa.sigma.reclamos.domain.CanalReclamo;
import com.ciemsa.sigma.reclamos.domain.FotoRechazadaException;
import com.ciemsa.sigma.reclamos.domain.FotoRechazadaException.Motivo;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.JsonNode;

/**
 * Llamadas a la API de bots de Telegram con {@link RestClient}, sin librerías de Telegram.
 *
 * <p>La URL de la API lleva el token adentro ({@code /bot<token>/metodo}), y las excepciones de
 * {@code RestClient} incluyen la URL en su mensaje. Por eso cualquier falla se convierte en {@link
 * CanalNoDisponibleException} con solo el método y el status, sin encadenar la excepción original:
 * ni el token ni la URL llegan a un log o a una respuesta.
 */
public class ClienteTelegram {

  /** Lo que devuelve getFile: dónde descargar el archivo y su tamaño, si Telegram lo informa. */
  public record ArchivoTelegram(String ruta, Long tamanio) {}

  /** Una ruta de archivo de Telegram (photos/file_1.jpg): sin «..» ni caracteres raros. */
  private static final Pattern RUTA = Pattern.compile("[A-Za-z0-9_./-]+");

  private final RestClient http;
  private final String token;

  /**
   * {@code builder} con la URL base y los timeouts ya puestos (o enlazado a un mock en los tests).
   */
  public ClienteTelegram(RestClient.Builder builder, String token) {
    this.http = builder.build();
    this.token = token;
  }

  public void sendMessage(Map<String, Object> cuerpo) {
    llamar("sendMessage", cuerpo);
  }

  public void answerCallbackQuery(String idCallback) {
    llamar("answerCallbackQuery", Map.of("callback_query_id", idCallback));
  }

  public ArchivoTelegram getFile(String idArchivo) {
    JsonNode resultado = llamar("getFile", Map.of("file_id", idArchivo));
    String ruta = resultado.path("file_path").asString("");
    if (!RUTA.matcher(ruta).matches() || ruta.contains("..")) {
      throw new CanalNoDisponibleException(CanalReclamo.TELEGRAM, "getFile", null);
    }
    long tamanio = resultado.path("file_size").asLong(-1);
    return new ArchivoTelegram(ruta, tamanio < 0 ? null : tamanio);
  }

  /**
   * Descarga el archivo leyendo como mucho {@code tamanioMaximo} + 1 bytes: si Telegram no informó
   * el tamaño, o informó mal, una foto más grande se corta y se rechaza igual.
   */
  public byte[] descargar(ArchivoTelegram archivo, long tamanioMaximo) {
    if (archivo.tamanio() != null && archivo.tamanio() > tamanioMaximo) {
      throw new FotoRechazadaException(Motivo.DEMASIADO_GRANDE);
    }
    Descarga descarga;
    try {
      descarga =
          http.get()
              .uri("/file/bot" + token + "/" + archivo.ruta())
              .exchange(
                  (pedido, respuesta) -> {
                    if (respuesta.getStatusCode().isError()) {
                      return new Descarga(null, respuesta.getStatusCode().value());
                    }
                    try (InputStream cuerpo = respuesta.getBody()) {
                      return new Descarga(cuerpo.readNBytes(limite(tamanioMaximo)), 200);
                    }
                  });
    } catch (RestClientException | UncheckedIOException ex) {
      throw falla("descargar", ex);
    }
    if (descarga == null || descarga.contenido() == null) {
      throw new CanalNoDisponibleException(
          CanalReclamo.TELEGRAM, "descargar", descarga == null ? null : descarga.status());
    }
    return descarga.contenido();
  }

  private record Descarga(byte[] contenido, int status) {}

  private static int limite(long tamanioMaximo) {
    return (int) Math.min(Integer.MAX_VALUE - 8L, tamanioMaximo + 1);
  }

  /** POST a un método de la API; devuelve su «result». */
  private JsonNode llamar(String metodo, Map<String, Object> cuerpo) {
    JsonNode respuesta;
    try {
      respuesta =
          http.post()
              .uri("/bot" + token + "/" + metodo)
              .contentType(MediaType.APPLICATION_JSON)
              .body(cuerpo)
              .retrieve()
              .body(JsonNode.class);
    } catch (RestClientException | UncheckedIOException ex) {
      throw falla(metodo, ex);
    }
    if (respuesta == null || !respuesta.path("ok").asBoolean(false)) {
      throw new CanalNoDisponibleException(CanalReclamo.TELEGRAM, metodo, null);
    }
    return respuesta.path("result");
  }

  /** Solo el método y el status: la excepción original lleva la URL con el token. */
  private static CanalNoDisponibleException falla(String metodo, RuntimeException ex) {
    Integer status =
        ex instanceof RestClientResponseException respuesta
            ? respuesta.getStatusCode().value()
            : null;
    return new CanalNoDisponibleException(CanalReclamo.TELEGRAM, metodo, status);
  }
}
