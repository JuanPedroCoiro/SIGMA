package com.ciemsa.sigma.ot.application;

import com.ciemsa.sigma.activos.InstalacionService;
import com.ciemsa.sigma.ot.domain.InstalacionesInvalidasException;
import com.ciemsa.sigma.ot.domain.OrdenTrabajo;
import com.ciemsa.sigma.ot.infrastructure.OrdenTrabajoRepository;
import com.ciemsa.sigma.shared.domain.ReglaNegocioException;
import com.ciemsa.sigma.shared.seguridad.UsuarioActual;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Programar OTs preventivas (HU-06, CU-6): una OT Pendiente por instalación, sin incidente ni SLA.
 * Todo o nada: si una instalación no es válida, o falla la asignación opcional, no se crea ninguna.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class PreventivaOtService {

  private final OrdenTrabajoRepository ordenTrabajoRepository;
  private final InstalacionService instalacionService;
  private final AsignacionOtService asignacionOtService;
  private final ArmadorDetalleOt armadorDetalleOt;
  private final UsuarioActual usuarioActual;
  private final Clock clock;
  private final ZoneId zonaHoraria;
  private final ApplicationEventPublisher eventos;

  public List<DetalleOt> programar(ProgramarPreventivasCommand cmd) {
    Instant ahora = Instant.now(clock);
    verificarFechaPrevista(cmd.fechaPrevista(), ahora);
    if (cmd.conAsignacion() && (cmd.idCuadrilla() == null || cmd.fechaEjecucion() == null)) {
      throw new ReglaNegocioException(
          "Para asignar al crear, elegí la cuadrilla y la fecha de ejecución.");
    }
    Set<Long> ids = new LinkedHashSet<>(cmd.idsInstalacion()); // sin repetidas, en el orden pedido
    verificarInstalaciones(ids);
    if (cmd.conAsignacion()) {
      asignacionOtService.verificarDestino(cmd.idCuadrilla(), cmd.fechaEjecucion());
    }
    List<OrdenTrabajo> ordenes =
        ids.stream()
            .map(id -> OrdenTrabajo.preventiva(id, cmd.descripcion(), cmd.fechaPrevista(), ahora))
            .toList();
    ordenTrabajoRepository.saveAll(ordenes);
    Long idUsuario = usuarioActual.id();
    ordenes.forEach(ot -> ot.extraerEventos(idUsuario).forEach(eventos::publishEvent));

    if (cmd.conAsignacion()) {
      // CU-2: cuadrilla y fecha ya se validaron arriba, antes de guardar
      return asignacionOtService.asignar(
          ordenes.stream().map(OrdenTrabajo::getId).toList(),
          cmd.idCuadrilla(),
          cmd.fechaEjecucion());
    }
    return armadorDetalleOt.armar(ordenes, ahora);
  }

  /** Como la fecha de ejecución (2a): «hoy» en Montevideo, no en UTC. */
  private void verificarFechaPrevista(LocalDate fechaPrevista, Instant ahora) {
    LocalDate hoy = LocalDate.ofInstant(ahora, zonaHoraria);
    if (Objects.requireNonNull(fechaPrevista).isBefore(hoy)) {
      throw new ReglaNegocioException("La fecha prevista no puede ser anterior a hoy.");
    }
  }

  private void verificarInstalaciones(Set<Long> ids) {
    Set<Long> activas = instalacionService.idsActivas(ids);
    List<Long> invalidas = ids.stream().filter(id -> !activas.contains(id)).toList();
    if (!invalidas.isEmpty()) {
      throw new InstalacionesInvalidasException(invalidas);
    }
  }
}
