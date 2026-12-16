package com.ciemsa.sigma.planificacion;

import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Planificación semanal por cuadrilla (HU-06, CU-6): solo la Jefatura. */
@RestController
@RequestMapping("/api/v1/planificacion")
@RequiredArgsConstructor
@PreAuthorize("hasRole('JEFATURA')")
public class PlanificacionController {

  private final PlanificacionService planificacionService;

  /**
   * La semana que contiene {@code desde} (de lunes a domingo; si no es lunes, se toma el de esa
   * semana). Sin {@code desde} o con una fecha mal escrita, 400 /errores/validacion. Para mover una
   * OT de día o de cuadrilla, POST /api/v1/ordenes/asignar (CU-2).
   */
  @GetMapping
  public PlanificacionSemanal semana(
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde) {
    return planificacionService.semana(desde);
  }
}
