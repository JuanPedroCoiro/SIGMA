package com.ciemsa.sigma.reclamos.domain;

/**
 * La respuesta del modelo tal como vino, sin validar, y los tokens que usó: una respuesta inválida
 * también se paga.
 */
public record RespuestaModelo(String json, long tokensEntrada, long tokensSalida) {

  /** Sin el contenido: puede repetir lo que escribió la persona. */
  @Override
  public String toString() {
    return "RespuestaModelo[tokensEntrada=%d, tokensSalida=%d]"
        .formatted(tokensEntrada, tokensSalida);
  }
}
