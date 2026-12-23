package com.ciemsa.sigma.reclamos.domain;

/**
 * El modelo no respondió o respondió con un error. Solo el status, sin encadenar la excepción
 * original: puede llevar la clave del proveedor o el texto de la persona.
 */
public class ModeloNoDisponibleException extends RuntimeException {

  /** {@code status} null si no hubo respuesta. */
  public ModeloNoDisponibleException(Integer status) {
    super(
        "El modelo de IA no está disponible"
            + (status == null ? " (sin respuesta)" : " (status " + status + ")"));
  }
}
