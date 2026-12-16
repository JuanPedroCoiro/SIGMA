package com.ciemsa.sigma.ot.domain;

import java.time.Instant;

/**
 * El Operador o la Jefatura verificó una OT cerrada (HU-09, CU-5 3b). Con NO_COMUNICA se publica
 * después del EstadoOrdenCambiado a ASIGNADA. {@code comentario} puede ser null.
 */
public record OrdenVerificada(
    Long idOrdenTrabajo,
    ResultadoVerificacion resultado,
    String comentario,
    Long idUsuario,
    Instant ocurridoEn) {}
