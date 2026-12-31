package com.ciemsa.sigma.reclamos.domain;

/**
 * El canal no respondió o respondió con un error (red, timeout, HTTP). El mensaje dice solo el
 * canal, la operación y el status: nunca la URL, que en Telegram lleva el token adentro. Por eso
 * tampoco encadena la excepción original.
 */
public class CanalNoDisponibleException extends RuntimeException {

  private final CanalReclamo canal;
  private final String operacion;
  private final Integer status;

  /** {@code status} null si no hubo respuesta (timeout o red). */
  public CanalNoDisponibleException(CanalReclamo canal, String operacion, Integer status) {
    super(
        "El canal "
            + canal
            + " falló en "
            + operacion
            + (status == null ? " (sin respuesta)" : " (status " + status + ")"));
    this.canal = canal;
    this.operacion = operacion;
    this.status = status;
  }

  public CanalReclamo getCanal() {
    return canal;
  }

  public String getOperacion() {
    return operacion;
  }

  public Integer getStatus() {
    return status;
  }
}
