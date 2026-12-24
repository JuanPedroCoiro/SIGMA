package com.ciemsa.sigma.reclamos.api;

import com.ciemsa.sigma.ot.application.RegistrarIncidenteCommand;
import com.ciemsa.sigma.ot.domain.OrigenIncidente;
import com.ciemsa.sigma.ot.domain.Prioridad;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Los datos del incidente que confirma el Operador al convertir (CU-23 paso 11). Son los de CU-1
 * sin el origen, que siempre es Mensajería.
 */
public record ConvertirReclamoRequest(
    @NotNull(message = "Elegí la instalación.") Long idInstalacion,
    @NotNull(message = "Elegí la categoría de la falla.") Long idCategoriaFalla,
    Prioridad prioridad,
    @NotBlank(message = "Describí la falla.")
        @Size(max = 2000, message = "La descripción admite hasta 2000 caracteres.")
        String descripcion,
    @Size(max = 150, message = "El tercero admite hasta 150 caracteres.") String tercero,
    @Size(max = 500, message = "La causa admite hasta 500 caracteres.") String causa) {

  RegistrarIncidenteCommand aComando() {
    return new RegistrarIncidenteCommand(
        idInstalacion,
        OrigenIncidente.MENSAJERIA,
        idCategoriaFalla,
        prioridad,
        descripcion,
        tercero,
        causa);
  }
}
