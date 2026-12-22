package com.ciemsa.sigma.reclamos.infrastructure.telegram;

import com.ciemsa.sigma.reclamos.domain.MensajeEntrante;

/** Qué hacer con un update de Telegram. {@code motivo} va al log: nunca lleva el contenido. */
public sealed interface ResultadoUpdate {

  /** Un mensaje de una persona en un chat privado: se procesa. */
  record Mensaje(MensajeEntrante mensaje) implements ResultadoUpdate {}

  /**
   * Un update que no usamos (grupos, canales, editados, otros tipos): se responde 200 y nada más.
   */
  record Ignorado(String motivo) implements ResultadoUpdate {}

  /** Un cuerpo que no se entiende: 200 igual, porque si no Telegram lo reintenta. */
  record NoEntendido(String motivo) implements ResultadoUpdate {}
}
