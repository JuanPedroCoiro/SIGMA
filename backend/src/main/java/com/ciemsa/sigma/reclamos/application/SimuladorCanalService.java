package com.ciemsa.sigma.reclamos.application;

import com.ciemsa.sigma.reclamos.domain.CanalReclamo;
import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje;
import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje.Foto;
import com.ciemsa.sigma.reclamos.domain.MensajeEntrante;
import com.ciemsa.sigma.reclamos.infrastructure.simulado.CanalSimulado;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.stereotype.Service;

/**
 * Manda mensajes como si fuera la persona, por el mismo camino que Telegram: el mismo mensaje
 * normalizado, el mismo control de repetidos y el mismo proceso asíncrono (#183).
 */
@Service
@RequiredArgsConstructor
@ConditionalOnBooleanProperty("sigma.canales.simulado.habilitado")
public class SimuladorCanalService {

  private final CanalSimulado canal;
  private final RecepcionMensajesService recepcion;
  private final Clock clock;

  /** Un mensaje enviado: su id externo y si era un repetido. */
  public record Envio(String idExterno, boolean repetido) {}

  /** {@code idExterno} null: se genera uno nuevo. Con el mismo id, cuenta como repetido. */
  public Envio enviar(String idChat, String idExterno, ContenidoMensaje contenido) {
    String id = idExterno == null || idExterno.isBlank() ? UUID.randomUUID().toString() : idExterno;
    MensajeEntrante mensaje =
        new MensajeEntrante(CanalReclamo.SIMULADO, idChat, id, clock.instant(), contenido);
    return new Envio(id, !recepcion.aceptar(mensaje));
  }

  /** La foto se guarda en el canal y viaja como referencia, igual que el file_id de Telegram. */
  public Envio enviarFoto(String idChat, String idExterno, byte[] contenido, String leyenda) {
    return enviar(idChat, idExterno, new Foto(canal.recibirFoto(contenido), leyenda));
  }

  public List<RespuestaSimulada> respuestas(String idChat) {
    return canal.respuestas(idChat).stream().map(RespuestaSimulada::de).toList();
  }

  public void borrarRespuestas(String idChat) {
    canal.borrarRespuestas(idChat);
  }
}
