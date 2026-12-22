package com.ciemsa.sigma.shared.domain;

/**
 * El pedido no trae una credencial válida que no es la sesión, como el secreto de un webhook (401).
 */
public class NoAutenticadoException extends DomainException {

  public NoAutenticadoException(String tipo, String mensaje) {
    super(tipo, mensaje);
  }
}
