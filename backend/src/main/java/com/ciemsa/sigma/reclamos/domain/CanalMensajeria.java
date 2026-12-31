package com.ciemsa.sigma.reclamos.domain;

import java.util.List;

/**
 * Puerto de un canal de mensajería (RF-31, RNF-12): por acá SIGMA le contesta a la persona sin
 * saber si es Telegram, el simulado o, más adelante, WhatsApp. Cada adaptador se elige por su
 * {@link CanalReclamo}. Se llama siempre fuera de una transacción: son llamadas de red.
 */
public interface CanalMensajeria {

  CanalReclamo canal();

  void enviarTexto(String idChat, String texto);

  /** Texto con botones (Sí / Corregir, elegir la instalación): la elección vuelve como mensaje. */
  void enviarOpciones(String idChat, String texto, List<Opcion> opciones);

  /** Texto con el pedido de compartir la ubicación. */
  void pedirUbicacion(String idChat, String texto);

  /**
   * El contenido de una foto que mandó la persona, ya controlado: hasta 10 MB y de un tipo
   * reconocido por sus bytes. Lanza {@link FotoRechazadaException} si no cumple.
   */
  FotoRecibida descargarFoto(ContenidoMensaje.Foto foto);

  /** Avisa al canal que se recibió la elección de un botón (en Telegram, answerCallbackQuery). */
  void confirmarEleccion(ContenidoMensaje.BotonElegido boton);
}
