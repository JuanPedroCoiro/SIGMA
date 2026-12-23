package com.ciemsa.sigma.reclamos.domain;

import java.util.Objects;

/**
 * Lo único que recibe el modelo: el texto de la persona, con los datos personales tapados, y qué se
 * le había preguntado (null si es el primer mensaje). Ni el chat, ni el nombre, ni el teléfono.
 */
public record ConsultaModelo(String texto, DatoReclamo preguntado) {

  public ConsultaModelo {
    Objects.requireNonNull(texto);
  }

  /** Sin el texto, por si alguien lo loguea. */
  @Override
  public String toString() {
    return "ConsultaModelo[preguntado=%s, largo=%d]".formatted(preguntado, texto.length());
  }
}
