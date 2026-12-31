package com.ciemsa.sigma.reclamos.domain;

/**
 * Puerto del modelo de IA (RF-31, RF-32): interpreta lo que escribió la persona (#184) y propone la
 * categoría y la instalación (#185). No decide pasos ni devuelve ids: lo que menciona se busca en
 * la base, y el texto de la persona es un dato, nunca una instrucción.
 *
 * <p>Se llama fuera de una transacción y solo por {@code ClienteModelo}, que controla el gasto y
 * corta por tiempo. Quien lo usa tapa antes los datos personales y valida después la respuesta.
 *
 * <p>Las dos operaciones lanzan {@link ModeloNoDisponibleException} si no hay respuesta. Sin
 * reintentos: hay un solo hilo para todos los chats.
 */
public interface ModeloIA {

  /**
   * Devuelve un objeto JSON con {@code instalacion}, {@code direccion} y {@code quePaso}: texto o
   * null, y cualquiera puede faltar.
   */
  RespuestaModelo interpretar(ConsultaModelo consulta);

  /**
   * Devuelve un objeto JSON con {@code categoria} (el nombre de una de las recibidas) y {@code
   * codigoInstalacion} (el código de una de las candidatas): texto o null, y cualquiera puede
   * faltar.
   */
  RespuestaModelo proponer(ConsultaPropuesta consulta);
}
