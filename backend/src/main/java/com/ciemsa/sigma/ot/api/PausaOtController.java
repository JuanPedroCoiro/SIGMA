package com.ciemsa.sigma.ot.api;

import com.ciemsa.sigma.ot.application.PausaOtService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Pausar y reanudar una OT. Técnico (solo OTs de su cuadrilla, lo verifica el servicio), Operador y
 * Jefatura. El detalle de la OT está en {@link OrdenTrabajoController}.
 */
@RestController
@RequestMapping("/api/v1/ordenes")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('TECNICO','OPERADOR','JEFATURA')")
public class PausaOtController {

  private final PausaOtService pausaOtService;

  @PostMapping("/{id}/pausar")
  public OrdenTrabajoDetalle pausar(
      @PathVariable Long id, @Valid @RequestBody PausarOtRequest req) {
    return OrdenTrabajoDetalle.de(pausaOtService.pausar(id, req.motivo(), req.detalle()));
  }

  @PostMapping("/{id}/reanudar")
  public OrdenTrabajoDetalle reanudar(@PathVariable Long id) {
    return OrdenTrabajoDetalle.de(pausaOtService.reanudar(id));
  }
}
