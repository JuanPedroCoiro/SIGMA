package com.ciemsa.sigma.reclamos.infrastructure.telegram;

import com.ciemsa.sigma.reclamos.domain.CanalReclamo;
import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje;
import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje.BotonElegido;
import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje.Foto;
import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje.NoAdmitido;
import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje.Texto;
import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje.Ubicacion;
import com.ciemsa.sigma.reclamos.domain.MensajeEntrante;
import com.ciemsa.sigma.reclamos.infrastructure.telegram.ResultadoUpdate.Ignorado;
import com.ciemsa.sigma.reclamos.infrastructure.telegram.ResultadoUpdate.Mensaje;
import com.ciemsa.sigma.reclamos.infrastructure.telegram.ResultadoUpdate.NoEntendido;
import com.ciemsa.sigma.shared.domain.ReglaNegocioException;
import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.Optional;
import java.util.stream.StreamSupport;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Convierte un update de Telegram en un {@link MensajeEntrante}, sin nada de Telegram (RNF-12). Lee
 * el JSON como árbol, así los campos que no conoce no molestan.
 *
 * <ul>
 *   <li>Mensajes de chats privados: texto, foto (la más grande, con la leyenda), ubicación (también
 *       la de un lugar, venue) y lo demás (audio, sticker, documento) como no admitido.
 *   <li>callback_query de un chat privado: la opción elegida. Sin mensaje, se ignora.
 *   <li>Grupos, canales, mensajes editados y cualquier otro tipo de update: se ignoran.
 * </ul>
 */
@Component
@ConditionalOnBooleanProperty("sigma.canales.telegram.habilitado")
public class NormalizadorTelegram {

  private final JsonMapper json;
  private final Clock clock;

  public NormalizadorTelegram(JsonMapper json, Clock clock) {
    this.json = json;
    this.clock = clock;
  }

  public ResultadoUpdate normalizar(String cuerpo) {
    JsonNode update;
    try {
      update = json.readTree(cuerpo);
    } catch (JacksonException ex) {
      return new NoEntendido("el cuerpo no es JSON");
    }
    if (update == null || !update.isObject()) {
      return new NoEntendido("el cuerpo no es un objeto JSON");
    }
    JsonNode idUpdate = update.path("update_id");
    if (!idUpdate.isIntegralNumber()) {
      return new NoEntendido("sin update_id");
    }
    String idExterno = String.valueOf(idUpdate.asLong());
    try {
      if (update.has("message")) {
        return mensaje(idExterno, update.path("message"));
      }
      if (update.has("callback_query")) {
        return eleccion(idExterno, update.path("callback_query"));
      }
      return new Ignorado("tipo de update que no se usa");
    } catch (ReglaNegocioException ex) {
      return new NoEntendido("datos del mensaje inválidos");
    }
  }

  private ResultadoUpdate mensaje(String idExterno, JsonNode mensaje) {
    Optional<String> idChat = chatPrivado(mensaje.path("chat"));
    if (idChat.isEmpty()) {
      return new Ignorado("no es un chat privado");
    }
    long fecha = mensaje.path("date").asLong(-1);
    Instant enviadoEn = fecha < 0 ? clock.instant() : Instant.ofEpochSecond(fecha);
    return new Mensaje(
        new MensajeEntrante(
            CanalReclamo.TELEGRAM, idChat.get(), idExterno, enviadoEn, contenido(mensaje)));
  }

  private static ContenidoMensaje contenido(JsonNode mensaje) {
    JsonNode texto = mensaje.path("text");
    if (texto.isString()) {
      return new Texto(texto.asString());
    }
    JsonNode fotos = mensaje.path("photo");
    if (fotos.isArray() && !fotos.isEmpty()) {
      return new Foto(masGrande(fotos).path("file_id").asString(""), leyenda(mensaje));
    }
    JsonNode ubicacion = mensaje.path("location");
    if (ubicacion.isObject()) {
      JsonNode latitud = ubicacion.path("latitude");
      JsonNode longitud = ubicacion.path("longitude");
      if (!latitud.isNumber() || !longitud.isNumber()) {
        throw new ReglaNegocioException("Ubicación sin coordenadas.");
      }
      return new Ubicacion(latitud.decimalValue(), longitud.decimalValue());
    }
    return new NoAdmitido();
  }

  /** Telegram manda la misma foto en varios tamaños: la de más píxeles, y si empatan, más bytes. */
  private static JsonNode masGrande(JsonNode fotos) {
    return StreamSupport.stream(fotos.spliterator(), false)
        .max(
            Comparator.comparingLong(
                    (JsonNode foto) -> foto.path("width").asLong(0) * foto.path("height").asLong(0))
                .thenComparingLong(foto -> foto.path("file_size").asLong(0)))
        .orElseThrow();
  }

  private static String leyenda(JsonNode mensaje) {
    JsonNode leyenda = mensaje.path("caption");
    return leyenda.isString() ? leyenda.asString() : null;
  }

  private ResultadoUpdate eleccion(String idExterno, JsonNode callback) {
    JsonNode mensaje = callback.path("message");
    if (!mensaje.isObject()) {
      return new Ignorado("callback sin mensaje");
    }
    Optional<String> idChat = chatPrivado(mensaje.path("chat"));
    if (idChat.isEmpty()) {
      return new Ignorado("callback que no es de un chat privado");
    }
    JsonNode valor = callback.path("data");
    if (!valor.isString()) {
      return new Ignorado("callback sin data");
    }
    String idCallback = callback.path("id").isString() ? callback.path("id").asString() : null;
    return new Mensaje(
        new MensajeEntrante(
            CanalReclamo.TELEGRAM,
            idChat.get(),
            idExterno,
            clock.instant(),
            new BotonElegido(valor.asString(), idCallback)));
  }

  /** El id del chat, solo si es privado (una persona con el bot). */
  private static Optional<String> chatPrivado(JsonNode chat) {
    if (!"private".equals(chat.path("type").asString("")) || !chat.path("id").isIntegralNumber()) {
      return Optional.empty();
    }
    return Optional.of(String.valueOf(chat.path("id").asLong()));
  }
}
