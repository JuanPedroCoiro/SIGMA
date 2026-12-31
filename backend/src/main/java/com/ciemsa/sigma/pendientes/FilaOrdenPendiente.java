package com.ciemsa.sigma.pendientes;

import com.ciemsa.sigma.ot.domain.EstadoOT;
import com.ciemsa.sigma.ot.domain.MotivoPausa;
import com.ciemsa.sigma.ot.domain.Prioridad;
import com.ciemsa.sigma.ot.domain.TipoOT;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Fila plana de la consulta del tablero: JPQL no arma records anidados. Instalación, cuadrilla e
 * incidente salen de joins al leer; la pausa, de la abierta (si la hay).
 */
public record FilaOrdenPendiente(
    Long id,
    String numero,
    TipoOT tipo,
    EstadoOT estado,
    EstadoOT estadoAnteriorPausa,
    Prioridad prioridad,
    Instant fechaLimite,
    String codigoInstalacion,
    String nombreInstalacion,
    String cuadrilla,
    LocalDate fechaEjecucion,
    LocalDate fechaPrevista,
    String numeroIncidente,
    MotivoPausa motivoPausa,
    String detallePausa,
    Instant inicioPausa,
    Instant creadoEn) {}
