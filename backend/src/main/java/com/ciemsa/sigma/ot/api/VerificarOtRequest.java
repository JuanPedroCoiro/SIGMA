package com.ciemsa.sigma.ot.api;

import com.ciemsa.sigma.ot.domain.OrdenTrabajo;
import com.ciemsa.sigma.ot.domain.ResultadoVerificacion;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Verificación remota de una OT cerrada (HU-09, CU-5 3b): el comentario es opcional. */
public record VerificarOtRequest(
    @NotNull(message = "Indicá si el cruce comunica.") ResultadoVerificacion resultado,
    @Size(
            max = OrdenTrabajo.LARGO_MAXIMO_COMENTARIO_VERIFICACION,
            message = "El comentario admite hasta 450 caracteres.")
        String comentario) {}
