package com.ciemsa.sigma.reclamos.infrastructure.simulado;

import com.ciemsa.sigma.reclamos.domain.CanalMensajeria;
import com.ciemsa.sigma.reclamos.domain.CanalNoDisponibleException;
import com.ciemsa.sigma.reclamos.domain.CanalReclamo;
import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje.BotonElegido;
import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje.Foto;
import com.ciemsa.sigma.reclamos.domain.FotoRecibida;
import com.ciemsa.sigma.reclamos.domain.Opcion;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.stereotype.Component;
import org.springframework.util.unit.DataSize;

/**
 * Canal de prueba (#183), para los tests y para la demo sin teléfono: lo que SIGMA le contesta a la
 * persona queda en memoria, y se lee con el endpoint del simulado. Se pierde al reiniciar, y tiene
 * topes (50 respuestas por chat, 200 chats, 20 fotos) porque en testing puede quedar prendido.
 */
@Component
@ConditionalOnBooleanProperty("sigma.canales.simulado.habilitado")
public class CanalSimulado implements CanalMensajeria {

  static final int RESPUESTAS_POR_CHAT = 50;
  static final int CHATS = 200;
  static final int FOTOS = 20;

  public enum TipoRespuesta {
    TEXTO,
    OPCIONES,
    PEDIDO_UBICACION
  }

  /** Lo que SIGMA le contestó a la persona. {@code opciones} vacía salvo en OPCIONES. */
  public record Respuesta(
      TipoRespuesta tipo, String texto, List<Opcion> opciones, Instant enviadaEn) {}

  private final Clock clock;
  private final long tamanioMaximoFoto;
  private final Map<String, Deque<Respuesta>> respuestas = topeDeEntradas(CHATS);
  private final Map<String, FotoRecibida> fotos = topeDeEntradas(FOTOS);

  public CanalSimulado(
      Clock clock, @Value("${sigma.canales.foto-tamanio-maximo}") DataSize tamanioMaximoFoto) {
    this.clock = clock;
    this.tamanioMaximoFoto = tamanioMaximoFoto.toBytes();
  }

  @Override
  public CanalReclamo canal() {
    return CanalReclamo.SIMULADO;
  }

  @Override
  public void enviarTexto(String idChat, String texto) {
    guardar(idChat, TipoRespuesta.TEXTO, texto, List.of());
  }

  @Override
  public void enviarOpciones(String idChat, String texto, List<Opcion> opciones) {
    guardar(idChat, TipoRespuesta.OPCIONES, texto, List.copyOf(opciones));
  }

  @Override
  public void pedirUbicacion(String idChat, String texto) {
    guardar(idChat, TipoRespuesta.PEDIDO_UBICACION, texto, List.of());
  }

  @Override
  public synchronized FotoRecibida descargarFoto(Foto foto) {
    FotoRecibida guardada = fotos.get(foto.idArchivo());
    if (guardada == null) {
      throw new CanalNoDisponibleException(canal(), "descargarFoto", 404);
    }
    return guardada;
  }

  /** En el simulado no hay nada que confirmar. */
  @Override
  public void confirmarEleccion(BotonElegido boton) {
    // Sin efecto: la persona simulada no espera confirmación del botón.
  }

  /**
   * Guarda la foto que «manda» la persona y devuelve su id, como el file_id de Telegram. Se
   * controla al subirla, con la misma regla que la descarga de Telegram (10 MB y tipo reconocido
   * por los bytes), para no guardar en memoria archivos que después se rechazarían.
   */
  public synchronized String recibirFoto(byte[] contenido) {
    FotoRecibida foto = FotoRecibida.de(contenido, tamanioMaximoFoto);
    String id = "sim-" + UUID.randomUUID();
    fotos.put(id, foto);
    return id;
  }

  /** Lo que se le contestó al chat, del más viejo al más nuevo. */
  public synchronized List<Respuesta> respuestas(String idChat) {
    Deque<Respuesta> delChat = respuestas.get(idChat);
    return delChat == null ? List.of() : List.copyOf(delChat);
  }

  public synchronized void borrarRespuestas(String idChat) {
    respuestas.remove(idChat);
  }

  private synchronized void guardar(
      String idChat, TipoRespuesta tipo, String texto, List<Opcion> opciones) {
    Deque<Respuesta> delChat = respuestas.computeIfAbsent(idChat, chat -> new ArrayDeque<>());
    if (delChat.size() == RESPUESTAS_POR_CHAT) {
      delChat.removeFirst();
    }
    delChat.addLast(new Respuesta(tipo, texto, opciones, clock.instant()));
  }

  /** Un mapa que, al pasar del tope, saca la entrada usada hace más tiempo. */
  private static <V> Map<String, V> topeDeEntradas(int tope) {
    return new LinkedHashMap<>(16, 0.75f, true) {
      @Override
      protected boolean removeEldestEntry(Map.Entry<String, V> masVieja) {
        return size() > tope;
      }
    };
  }
}
