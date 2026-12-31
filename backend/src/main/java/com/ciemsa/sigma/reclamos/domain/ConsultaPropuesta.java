package com.ciemsa.sigma.reclamos.domain;

import java.util.List;
import java.util.Objects;

/**
 * Lo único que recibe el modelo para proponer (#185): lo que contó la persona, con los datos
 * personales tapados, y las opciones entre las que puede elegir. Ni el chat, ni los ids de la base,
 * ni las coordenadas de la persona. {@code direccion} puede ser null.
 */
public record ConsultaPropuesta(
    String descripcion, String direccion, List<String> categorias, List<Candidata> instalaciones) {

  /**
   * Una instalación posible. {@code direccion} y {@code metros} (hasta la ubicación que mandó la
   * persona) pueden ser null.
   */
  public record Candidata(
      String codigo, String nombre, String ruta, String direccion, Long metros) {}

  public ConsultaPropuesta {
    Objects.requireNonNull(descripcion);
    categorias = List.copyOf(categorias);
    instalaciones = List.copyOf(instalaciones);
  }

  /** Sin los textos, por si alguien lo loguea. */
  @Override
  public String toString() {
    return "ConsultaPropuesta[categorias=%d, instalaciones=%d]"
        .formatted(categorias.size(), instalaciones.size());
  }
}
