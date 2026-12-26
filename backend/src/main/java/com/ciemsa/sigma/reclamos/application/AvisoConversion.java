package com.ciemsa.sigma.reclamos.application;

import com.ciemsa.sigma.reclamos.domain.CanalReclamo;

/** Hay que avisarle a la persona que su reclamo generó un incidente (CU-23 paso 12). */
public record AvisoConversion(
    CanalReclamo canal,
    String idChat,
    Long idReclamo,
    String numeroReclamo,
    String numeroIncidente) {}
