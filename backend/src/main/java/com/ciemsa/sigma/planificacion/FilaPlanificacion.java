package com.ciemsa.sigma.planificacion;

import com.ciemsa.sigma.ot.domain.EstadoOT;
import com.ciemsa.sigma.ot.domain.MotivoPausa;
import com.ciemsa.sigma.ot.domain.Prioridad;
import com.ciemsa.sigma.ot.domain.TipoOT;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Fila plana de las consultas de la planificación: JPQL no arma records anidados. La instalación y
 * la prioridad (del incidente) salen de joins; {@code motivoPausa}, de la pausa abierta, si la hay.
 */
public record FilaPlanificacion(
    Long id,
    String numero,
    TipoOT tipo,
    EstadoOT estado,
    Prioridad prioridad,
    Instant fechaLimite,
    Long idInstalacion,
    String codigoInstalacion,
    String nombreInstalacion,
    Long idCuadrilla,
    LocalDate fechaEjecucion,
    LocalDate fechaPrevista,
    MotivoPausa motivoPausa) {}
