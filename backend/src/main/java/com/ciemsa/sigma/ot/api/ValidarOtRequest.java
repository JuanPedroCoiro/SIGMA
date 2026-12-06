package com.ciemsa.sigma.ot.api;

import com.ciemsa.sigma.ot.domain.OrdenTrabajo;
import jakarta.validation.constraints.Size;

/**
 * Validación de una OT cerrada (HU-09, CU-5). {@code aceptarSinFotos}: la Jefatura ya vio la
 * advertencia de que falta la foto Antes o la Después (3a) y valida igual. {@code
 * motivoSinVerificacion}: por qué se valida sin una verificación «comunica» (3b); se ignora si la
 * hay. Sin cuerpo, es false y null.
 */
public record ValidarOtRequest(
    boolean aceptarSinFotos,
    @Size(
            max = OrdenTrabajo.LARGO_MAXIMO_OBSERVACION,
            message = "El motivo admite hasta 500 caracteres.")
        String motivoSinVerificacion) {}
