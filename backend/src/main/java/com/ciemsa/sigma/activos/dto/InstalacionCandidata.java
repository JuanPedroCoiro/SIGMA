package com.ciemsa.sigma.activos.dto;

import com.ciemsa.sigma.activos.Instalacion;

/**
 * Una instalación activa que la IA puede proponer para un reclamo (#185). Lleva la dirección porque
 * a veces el kilómetro está solo ahí. {@code direccion} puede ser null, y {@code metros} también:
 * solo se conoce si la persona mandó su ubicación.
 */
public record InstalacionCandidata(
    Long id, String codigo, String nombre, String ruta, String direccion, Long metros) {

  public static InstalacionCandidata de(Instalacion instalacion, Long metros) {
    return new InstalacionCandidata(
        instalacion.getId(),
        instalacion.getCodigo(),
        instalacion.getNombre(),
        instalacion.getRutaZona(),
        instalacion.getDireccion(),
        metros);
  }
}
