package com.ciemsa.sigma.ot.api;

import com.ciemsa.sigma.ot.application.ValidacionOtService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Verificación remota de una OT cerrada técnicamente (HU-09, CU-5 3b): el Operador, desde el centro
 * de monitoreo, o la Jefatura. Aparte de ValidacionOtController porque admite otro rol. Desde otro
 * estado que no sea Cerrada técnica, 400 /errores/transicion-invalida.
 */
@RestController
@RequestMapping("/api/v1/ordenes")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('OPERADOR', 'JEFATURA')")
public class VerificacionOtController {

  private final ValidacionOtService validacionOtService;

  /** «Comunica» deja la OT para validar; «no comunica» la devuelve a la misma cuadrilla. */
  @PostMapping("/{id}/verificacion")
  public OrdenTrabajoDetalle verificar(
      @PathVariable Long id, @Valid @RequestBody VerificarOtRequest req) {
    return OrdenTrabajoDetalle.de(
        validacionOtService.verificar(id, req.resultado(), req.comentario()));
  }
}
