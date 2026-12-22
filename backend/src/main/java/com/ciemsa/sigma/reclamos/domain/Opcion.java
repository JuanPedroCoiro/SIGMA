package com.ciemsa.sigma.reclamos.domain;

import com.ciemsa.sigma.shared.domain.ReglaNegocioException;

/** Un botón: lo que ve la persona y el valor que vuelve cuando lo elige. */
public record Opcion(String etiqueta, String valor) {

  public Opcion {
    if (etiqueta == null || etiqueta.isBlank() || valor == null || valor.isBlank()) {
      throw new ReglaNegocioException("La opción necesita etiqueta y valor.");
    }
  }
}
