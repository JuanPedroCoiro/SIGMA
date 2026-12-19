package com.ciemsa.sigma.reclamos.domain;

import java.time.Instant;

/**
 * Llegó un reclamo nuevo por un canal (CU-23 paso 2). No hay usuario de SIGMA: lo abre la persona.
 */
public record ReclamoRecibido(Long idReclamo, CanalReclamo canal, Instant ocurridoEn) {}
