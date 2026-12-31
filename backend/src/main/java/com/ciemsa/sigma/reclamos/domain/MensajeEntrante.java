package com.ciemsa.sigma.reclamos.domain;

import com.ciemsa.sigma.shared.domain.ReglaNegocioException;
import java.time.Instant;
import java.util.Objects;

/**
 * Un mensaje que llegó por un canal, ya normalizado: todos los canales entregan esto (RNF-12).
 * {@code idExterno} identifica el mensaje en el canal (update_id en Telegram) y sirve para
 * descartar los repetidos. {@code idChat} es un dato personal: nunca va a un log.
 */
public record MensajeEntrante(
    CanalReclamo canal,
    String idChat,
    String idExterno,
    Instant enviadoEn,
    ContenidoMensaje contenido) {

  /** El largo de las columnas id_chat de reclamo e id_externo de mensaje_recibido. */
  public static final int LARGO_ID = 100;

  public MensajeEntrante {
    Objects.requireNonNull(canal);
    Objects.requireNonNull(enviadoEn);
    Objects.requireNonNull(contenido);
    idChat = id(idChat, "El id del chat");
    idExterno = id(idExterno, "El id del mensaje");
  }

  private static String id(String valor, String que) {
    if (valor == null || valor.isBlank()) {
      throw new ReglaNegocioException(que + " no puede venir vacío.");
    }
    if (valor.length() > LARGO_ID) {
      throw new ReglaNegocioException(que + " no puede pasar de " + LARGO_ID + " caracteres.");
    }
    return valor;
  }

  /** Sin el id del chat ni el contenido, por si alguien lo loguea. */
  @Override
  public String toString() {
    return "MensajeEntrante[canal=%s, idExterno=%s, tipo=%s]"
        .formatted(canal, idExterno, contenido.getClass().getSimpleName());
  }
}
