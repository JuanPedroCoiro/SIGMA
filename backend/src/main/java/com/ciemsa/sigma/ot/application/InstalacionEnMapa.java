package com.ciemsa.sigma.ot.application;

import com.ciemsa.sigma.ot.domain.ColorMapa;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * Una instalación activa en el mapa (HU-11) con su color y los datos de su ficha emergente. La ruta
 * o zona es para filtrar el mapa.
 */
public record InstalacionEnMapa(
    Long id,
    String codigo,
    String nombre,
    String rutaZona,
    BigDecimal latitud,
    BigDecimal longitud,
    ColorMapa color,
    long fallasAbiertas,
    Instant proximoVencimiento) {}
