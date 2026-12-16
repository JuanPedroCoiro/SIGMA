package com.ciemsa.sigma.ot.infrastructure;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Una instalación activa con sus fallas abiertas contadas por situación (HU-11). {@code
 * fallasAbiertas} es la suma de las tres. {@code proximoVencimiento} es la fecha límite más próxima
 * de las que corren (puede haber pasado); null si ninguna corre o ninguna tiene SLA.
 */
public record FilaMapaInstalacion(
    Long id,
    String codigo,
    String nombre,
    String rutaZona,
    BigDecimal latitud,
    BigDecimal longitud,
    long fallasAbiertas,
    long vencidas,
    long enPlazo,
    long enEspera,
    Instant proximoVencimiento) {}
