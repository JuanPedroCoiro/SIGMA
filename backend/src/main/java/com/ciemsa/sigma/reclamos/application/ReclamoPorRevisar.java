package com.ciemsa.sigma.reclamos.application;

import com.ciemsa.sigma.reclamos.domain.CanalReclamo;
import java.time.Instant;

/**
 * Un reclamo en la bandeja (#186, CU-23 paso 10). La instalación es la que indicó la persona (null
 * si no la sabía); la categoría, la que propuso la IA (null si no hubo propuesta).
 */
public record ReclamoPorRevisar(
    Long id,
    String numero,
    CanalReclamo canal,
    Instant confirmadoEn,
    String descripcion,
    String codigoInstalacion,
    String nombreInstalacion,
    String direccion,
    String categoriaPropuesta,
    Long cantidadFotos) {}
