package com.ciemsa.sigma.shared.domain;

/**
 * El servidor no puede atender el pedido ahora; quien llama tiene que reintentar más tarde (503).
 */
public class ServicioNoDisponibleException extends DomainException {

  public ServicioNoDisponibleException(String tipo, String mensaje) {
    super(tipo, mensaje);
  }
}
