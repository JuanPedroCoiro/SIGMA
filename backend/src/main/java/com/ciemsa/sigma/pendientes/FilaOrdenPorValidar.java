package com.ciemsa.sigma.pendientes;

import com.ciemsa.sigma.ot.domain.OrigenIncidente;
import com.ciemsa.sigma.ot.domain.Prioridad;
import com.ciemsa.sigma.ot.domain.ResultadoVerificacion;
import com.ciemsa.sigma.ot.domain.TipoOT;
import java.time.Instant;

/**
 * Fila plana de las consultas de OTs por validar y por verificar: JPQL no arma records anidados.
 * {@code origen} es null en las preventivas; {@code resultadoVerificacion}, si no se verificó.
 */
public record FilaOrdenPorValidar(
    Long id,
    String numero,
    TipoOT tipo,
    Prioridad prioridad,
    String numeroIncidente,
    String codigoInstalacion,
    String nombreInstalacion,
    String nombreCuadrilla,
    Instant cerradaEn,
    Instant fechaLimite,
    Instant observadaEn,
    OrigenIncidente origen,
    ResultadoVerificacion resultadoVerificacion) {}
