package com.ciemsa.sigma.reclamos.domain;

/**
 * Puerto del modelo de IA (#184, RF-31): interpreta lo que escribió la persona. No decide pasos ni
 * devuelve ids: lo que menciona se busca en la base, y el texto es un dato, nunca una instrucción.
 *
 * <p>Se llama fuera de una transacción y solo desde {@code InterpreteMensajes}, que tapa los datos
 * personales, controla el gasto, corta por tiempo y valida la respuesta.
 */
public interface ModeloIA {

  /**
   * Devuelve un objeto JSON con {@code instalacion}, {@code direccion} y {@code quePaso}: texto o
   * null, y cualquiera puede faltar. Lanza {@link ModeloNoDisponibleException} si no hay respuesta.
   * Sin reintentos: hay un solo hilo para todos los chats.
   */
  RespuestaModelo interpretar(ConsultaModelo consulta);
}
