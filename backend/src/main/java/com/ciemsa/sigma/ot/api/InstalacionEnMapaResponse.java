package com.ciemsa.sigma.ot.api;

import com.ciemsa.sigma.ot.application.InstalacionEnMapa;
import com.ciemsa.sigma.ot.domain.ColorMapa;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * Una instalación en el mapa (HU-11): su marcador ({@code color}) y la ficha emergente ({@code
 * fallasAbiertas} y {@code proximoVencimiento}, null si no hay ninguna fecha límite corriendo).
 */
public record InstalacionEnMapaResponse(
    Long id,
    String codigo,
    String nombre,
    BigDecimal latitud,
    BigDecimal longitud,
    ColorMapa color,
    long fallasAbiertas,
    Instant proximoVencimiento) {

  public static InstalacionEnMapaResponse de(InstalacionEnMapa instalacion) {
    return new InstalacionEnMapaResponse(
        instalacion.id(),
        instalacion.codigo(),
        instalacion.nombre(),
        instalacion.latitud(),
        instalacion.longitud(),
        instalacion.color(),
        instalacion.fallasAbiertas(),
        instalacion.proximoVencimiento());
  }
}
