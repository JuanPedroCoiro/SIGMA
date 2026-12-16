package com.ciemsa.sigma.planificacion;

import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.mapping;
import static java.util.stream.Collectors.partitioningBy;
import static java.util.stream.Collectors.toList;

import com.ciemsa.sigma.administracion.CuadrillaService;
import com.ciemsa.sigma.administracion.dto.CuadrillaResponse;
import com.ciemsa.sigma.ot.domain.EstadoOT;
import com.ciemsa.sigma.planificacion.PlanificacionSemanal.CuadrillaSemana;
import com.ciemsa.sigma.planificacion.PlanificacionSemanal.Dia;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Planificación semanal por cuadrilla (HU-06, CU-6): qué tiene asignado cada cuadrilla activa en
 * cada día de la semana, qué tiene atrasado (#161) y qué queda sin asignar. Tres consultas en
 * total, sin importar cuántas cuadrillas u OTs haya. Mover o reprogramar una OT es la asignación de
 * CU-2 (AsignacionOtService), no una operación de este módulo.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PlanificacionService {

  /** Lo que la cuadrilla tiene por hacer: las cerradas y validadas no se planifican. */
  private static final List<EstadoOT> ESTADOS_ASIGNADOS =
      List.of(EstadoOT.ASIGNADA, EstadoOT.EN_PROCESO, EstadoOT.EN_PAUSA);

  // La pausa abierta es a lo sumo una (uq_pausa_ot_abierta): el join no duplica filas.
  private static final String SELECT =
      """
  select new com.ciemsa.sigma.planificacion.FilaPlanificacion(
      o.id, o.numero, o.tipo, o.estado, inc.prioridad, o.fechaLimite,
      ins.id, ins.codigo, ins.nombre, o.idCuadrilla, o.fechaEjecucion, o.fechaPrevista,
      p.motivo)
  from OrdenTrabajo o
      join Instalacion ins on ins.id = o.idInstalacion
      left join o.incidente inc
      left join o.pausas p on p.fin is null
  """;

  // Las de la semana y, si corresponde, las atrasadas: anteriores a hoy y a la semana. Por fecha y,
  // dentro del mismo día, primero las que vencen antes.
  private static final String DE_LA_SEMANA =
      SELECT
          + """
    where o.estado in :estados and o.idCuadrilla is not null
        and o.fechaEjecucion <= :hasta
        and (o.fechaEjecucion >= :desde
            or (:conAtrasadas = true and o.fechaEjecucion < :hoy))
    order by o.fechaEjecucion, o.fechaLimite nulls last, o.id""";

  // Primero las que vencen antes; las preventivas (sin SLA), por fecha prevista.
  private static final String SIN_ASIGNAR =
      SELECT
          + """
    where o.estado = :estado
    order by o.fechaLimite nulls last, o.fechaPrevista nulls last, o.creadoEn, o.id""";

  private final EntityManager entityManager;
  private final CuadrillaService cuadrillaService;
  private final Clock clock;
  private final ZoneId zonaHoraria;

  /**
   * La semana de {@code fecha}: si no es lunes, se toma el lunes de esa semana. Las atrasadas solo
   * se buscan si la semana es la actual o una futura (hoy en Montevideo).
   */
  public PlanificacionSemanal semana(LocalDate fecha) {
    LocalDate desde = fecha.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    LocalDate hasta = desde.plusDays(6);
    Instant ahora = Instant.now(clock);
    LocalDate hoy = LocalDate.ofInstant(ahora, zonaHoraria);

    // Por cuadrilla: true = atrasadas (antes de la semana), false = las de la semana.
    Map<Long, Map<Boolean, List<FilaPlanificacion>>> asignadas =
        entityManager
            .createQuery(DE_LA_SEMANA, FilaPlanificacion.class)
            .setParameter("estados", ESTADOS_ASIGNADOS)
            .setParameter("desde", desde)
            .setParameter("hasta", hasta)
            .setParameter("conAtrasadas", !hasta.isBefore(hoy))
            .setParameter("hoy", hoy)
            .getResultStream()
            .collect(
                groupingBy(
                    FilaPlanificacion::idCuadrilla,
                    partitioningBy(fila -> fila.fechaEjecucion().isBefore(desde), toList())));

    List<CuadrillaSemana> cuadrillas =
        cuadrillaService.listar().stream()
            .filter(CuadrillaResponse::activa)
            .map(c -> cuadrillaSemana(c, desde, hasta, ahora, asignadas.get(c.id())))
            .toList();

    List<OrdenPlanificada> sinAsignar =
        entityManager
            .createQuery(SIN_ASIGNAR, FilaPlanificacion.class)
            .setParameter("estado", EstadoOT.PENDIENTE)
            .getResultStream()
            .map(fila -> OrdenPlanificada.de(fila, ahora))
            .toList();

    return new PlanificacionSemanal(desde, hasta, cuadrillas, sinAsignar);
  }

  private static CuadrillaSemana cuadrillaSemana(
      CuadrillaResponse c,
      LocalDate desde,
      LocalDate hasta,
      Instant ahora,
      Map<Boolean, List<FilaPlanificacion>> filas) {
    List<FilaPlanificacion> deLaSemana = filas == null ? List.of() : filas.get(false);
    List<FilaPlanificacion> atrasadas = filas == null ? List.of() : filas.get(true);
    Map<LocalDate, List<OrdenPlanificada>> porDia =
        deLaSemana.stream()
            .collect(
                groupingBy(
                    FilaPlanificacion::fechaEjecucion,
                    mapping(fila -> OrdenPlanificada.de(fila, ahora), toList())));
    return new CuadrillaSemana(
        c.id(),
        c.nombre(),
        c.tecnicosActivos(),
        dias(desde, hasta, porDia),
        atrasadas.stream().map(fila -> OrdenPlanificada.de(fila, ahora)).toList());
  }

  /** Los 7 días, también los que no tienen OTs. */
  private static List<Dia> dias(
      LocalDate desde, LocalDate hasta, Map<LocalDate, List<OrdenPlanificada>> porDia) {
    return desde
        .datesUntil(hasta.plusDays(1))
        .map(dia -> new Dia(dia, porDia.getOrDefault(dia, List.of())))
        .toList();
  }
}
