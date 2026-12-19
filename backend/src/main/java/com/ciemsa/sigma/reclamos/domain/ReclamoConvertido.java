package com.ciemsa.sigma.reclamos.domain;

import java.time.Instant;

/**
 * El Operador convirtió el reclamo en un incidente (CU-23 paso 12). {@code idCategoriaFalla} e
 * {@code idInstalacion} son lo que eligió la persona; {@code propuesta}, lo que sugirió la IA.
 */
public record ReclamoConvertido(
    Long idReclamo,
    Long idIncidente,
    PropuestaIa propuesta,
    Long idCategoriaFalla,
    Long idInstalacion,
    Long idUsuario,
    Instant ocurridoEn) {}
