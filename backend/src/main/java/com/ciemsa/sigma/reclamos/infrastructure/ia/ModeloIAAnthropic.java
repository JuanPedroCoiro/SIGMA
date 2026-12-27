package com.ciemsa.sigma.reclamos.infrastructure.ia;

import com.ciemsa.sigma.reclamos.domain.ConsultaModelo;
import com.ciemsa.sigma.reclamos.domain.ModeloIA;
import com.ciemsa.sigma.reclamos.domain.ModeloNoDisponibleException;
import com.ciemsa.sigma.reclamos.domain.RespuestaModelo;
import java.io.UncheckedIOException;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Los modelos de Anthropic por la Messages API (#184), con {@link RestClient} y sin SDK.
 *
 * <p>Las instrucciones van en {@code system} y el mensaje de la persona, como un campo de un JSON,
 * en {@code messages}: el escapado no la deja salir del dato. Cualquier falla se convierte en
 * {@link ModeloNoDisponibleException} solo con el status, sin encadenar la original, que puede
 * llevar el texto.
 */
public class ModeloIAAnthropic implements ModeloIA {

  static final String RUTA = "/v1/messages";
  static final String VERSION = "2026-10-21";

  /** Más del doble de lo que ocupan los tres campos. */
  static final int TOKENS_MAXIMOS = 512;

  private final RestClient http;
  private final JsonMapper json;
  private final String clave;
  private final String modelo;
  private final JsonNode esquema;

  /** {@code builder} con la URL y los timeouts ya puestos (o enlazado a un mock en los tests). */
  public ModeloIAAnthropic(
      RestClient.Builder builder, JsonMapper json, String clave, String modelo) {
    this.http = builder.build();
    this.json = json;
    this.clave = clave;
    this.modelo = modelo;
    this.esquema = json.readTree(InstruccionesModelo.ESQUEMA);
  }

  @Override
  public RespuestaModelo interpretar(ConsultaModelo consulta) {
    ResponseEntity<byte[]> respuesta;
    try {
      respuesta =
          http.post()
              .uri(RUTA)
              .headers(headers -> headers.setBearerAuth(clave))
              .header("anthropic-version", VERSION)
              .contentType(MediaType.APPLICATION_JSON)
              .accept(MediaType.APPLICATION_JSON)
              .body(pedido(consulta))
              .retrieve()
              .toEntity(byte[].class);
    } catch (RestClientResponseException ex) {
      throw new ModeloNoDisponibleException(ex.getStatusCode().value());
    } catch (RestClientException | UncheckedIOException ex) {
      throw new ModeloNoDisponibleException(null);
    }
    return leer(respuesta);
  }

  private ObjectNode pedido(ConsultaModelo consulta) {
    ObjectNode dato = json.createObjectNode();
    dato.put("pregunta", InstruccionesModelo.pregunta(consulta.preguntado()));
    dato.put("mensaje", consulta.texto());

    ObjectNode pedido = json.createObjectNode();
    pedido.put("model", modelo);
    pedido.put("max_tokens", TOKENS_MAXIMOS);
    // Es una extracción corta y con 8 s de límite: el razonamiento suma demora y se paga
    pedido.putObject("thinking").put("type", "disabled");
    pedido.put("system", InstruccionesModelo.TEXTO);
    pedido
        .putArray("messages")
        .addObject()
        .put("role", "user")
        .put("content", json.writeValueAsString(dato));
    ObjectNode salida = pedido.putObject("output_config");
    salida.put("effort", "low");
    salida.putObject("format").put("type", "json_schema").set("schema", esquema);
    return pedido;
  }

  /** Cortada o rechazada va sin contenido, pero con sus tokens: también se paga. */
  private RespuestaModelo leer(ResponseEntity<byte[]> respuesta) {
    JsonNode mensaje = null;
    if (respuesta.getBody() != null) {
      try {
        mensaje = json.readTree(respuesta.getBody());
      } catch (JacksonException ex) {
        // Queda en null: ilegible. No se encadena, puede citar el contenido
      }
    }
    if (mensaje == null || !mensaje.path("usage").isObject()) {
      throw new ModeloNoDisponibleException(respuesta.getStatusCode().value());
    }
    boolean completa = "end_turn".equals(mensaje.path("stop_reason").asString(null));
    JsonNode uso = mensaje.path("usage");
    return new RespuestaModelo(
        completa ? texto(mensaje.path("content")) : null,
        uso.path("input_tokens").asLong(0),
        uso.path("output_tokens").asLong(0));
  }

  /** El bloque de texto: antes puede venir uno de razonamiento. */
  private static String texto(JsonNode contenido) {
    for (JsonNode bloque : contenido) {
      if ("text".equals(bloque.path("type").asString(null))) {
        return bloque.path("text").asString(null);
      }
    }
    return null;
  }
}
