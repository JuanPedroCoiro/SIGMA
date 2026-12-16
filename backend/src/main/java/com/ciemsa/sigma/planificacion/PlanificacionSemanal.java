package com.ciemsa.sigma.planificacion;

import java.time.LocalDate;
import java.util.List;

/**
 * La semana de cada cuadrilla activa (HU-06, CU-6): de lunes ({@code desde}) a domingo ({@code
 * hasta}), siempre los 7 días, aunque no tengan OTs. Más las pendientes sin asignar, para
 * repartirlas. La cantidad por día (5a, solo como referencia) es el largo de {@code ordenes}.
 */
public record PlanificacionSemanal(
    LocalDate desde,
    LocalDate hasta,
    List<CuadrillaSemana> cuadrillas,
    List<OrdenPlanificada> pendientesSinAsignar) {

  /**
   * {@code tecnicosActivos}: con 0, la pantalla advierte al asignarle OTs (#124). {@code
   * atrasadas}: sus OTs asignadas, en proceso o en pausa con fecha de ejecución anterior a hoy y a
   * la semana (#161), por fecha; para reprogramarlas con CU-2. Solo en la semana actual o una
   * futura (en una pasada, vacía). No suman a la cantidad por día.
   */
  public record CuadrillaSemana(
      Long id,
      String nombre,
      long tecnicosActivos,
      List<Dia> dias,
      List<OrdenPlanificada> atrasadas) {}

  public record Dia(LocalDate fecha, List<OrdenPlanificada> ordenes) {}
}
