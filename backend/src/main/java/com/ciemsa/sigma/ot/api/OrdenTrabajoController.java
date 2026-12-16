package com.ciemsa.sigma.ot.api;

import com.ciemsa.sigma.ot.application.DetalleOtService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * El detalle de la OT (#127): Técnico (cualquiera, en solo lectura, #112), Operador y Jefatura; qué
 * OTs puede ver lo decide el servicio. Cada acción sobre /ordenes va en su propio controller.
 */
@RestController
@RequestMapping("/api/v1/ordenes")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('TECNICO','OPERADOR','JEFATURA')")
public class OrdenTrabajoController {

  private final DetalleOtService detalleOtService;

  @GetMapping("/{id}")
  public OrdenTrabajoDetalle obtener(@PathVariable Long id) {
    return OrdenTrabajoDetalle.de(detalleOtService.obtener(id));
  }
}
