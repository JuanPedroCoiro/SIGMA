package com.ciemsa.sigma.ot.api;

import com.ciemsa.sigma.ot.application.PreventivaOtService;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Programar OTs preventivas (HU-06, CU-6): solo la Jefatura. */
@RestController
@RequestMapping("/api/v1/ordenes")
@RequiredArgsConstructor
@PreAuthorize("hasRole('JEFATURA')")
public class PreventivaOtController {

  private final PreventivaOtService preventivaOtService;

  /**
   * 201 con el detalle de las OTs creadas, en el orden de las instalaciones (sin Location: es un
   * lote). Todo o nada: una instalación que no existe o está inactiva, 400
   * /errores/instalacion-invalida con {@code idsInstalacion}; con asignación, las mismas respuestas
   * que asignar (CU-2), como /errores/fecha-anterior (2a).
   */
  @PostMapping("/preventivas")
  @ResponseStatus(HttpStatus.CREATED)
  public List<OrdenTrabajoDetalle> programar(@Valid @RequestBody ProgramarPreventivasRequest req) {
    return preventivaOtService.programar(req.aComando()).stream()
        .map(OrdenTrabajoDetalle::de)
        .toList();
  }
}
