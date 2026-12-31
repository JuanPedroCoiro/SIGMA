package com.ciemsa.sigma.reclamos.domain;

import java.time.Instant;

/**
 * Llegó un reclamo por un canal: la persona confirmó el resumen (CU-23 paso 8) y espera en la
 * bandeja del Operador. Una conversación que se abandona no lo publica. No hay usuario de SIGMA.
 */
public record ReclamoRecibido(Long idReclamo, CanalReclamo canal, Instant ocurridoEn) {}
