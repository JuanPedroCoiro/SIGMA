package com.ciemsa.sigma.ot.domain;

import java.time.Instant;

/**
 * La Jefatura validó sin una verificación «comunica» e indicó por qué (CU-5 3b). Se publica después
 * del EstadoOrdenCambiado a VALIDADA.
 */
public record OrdenValidadaSinVerificacion(
    Long idOrdenTrabajo, String motivo, Long idUsuario, Instant ocurridoEn) {}
