package com.ciemsa.sigma.reclamos.domain;

import java.time.Instant;

/** El Operador descartó el reclamo (CU-23 11a), con el motivo y lo que había propuesto la IA. */
public record ReclamoDescartado(
    Long idReclamo,
    MotivoDescarte motivo,
    String detalle,
    PropuestaIa propuesta,
    Long idUsuario,
    Instant ocurridoEn) {}
