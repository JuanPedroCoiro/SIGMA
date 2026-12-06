package com.ciemsa.sigma.ot.application;

import com.ciemsa.sigma.administracion.UsuarioService;
import com.ciemsa.sigma.ot.domain.EstadoIncidente;
import com.ciemsa.sigma.ot.domain.EstadoOT;
import com.ciemsa.sigma.ot.domain.Incidente;
import com.ciemsa.sigma.ot.domain.OrdenTrabajo;
import com.ciemsa.sigma.ot.infrastructure.IncidenteRepository;
import com.ciemsa.sigma.ot.infrastructure.OrdenTrabajoRepository;
import com.ciemsa.sigma.shared.domain.NoEncontradoException;
import com.ciemsa.sigma.shared.seguridad.Rol;
import com.ciemsa.sigma.shared.seguridad.UsuarioActual;
import java.util.Optional;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

/**
 * Qué OTs puede ver y operar el usuario actual. Ver: cualquier OT, también un técnico de otra
 * cuadrilla, en solo lectura, para estar al tanto de lo que pasa en los cruces (#112); los roles
 * que no ven OTs los frena el {@code @PreAuthorize} de cada controller antes de llegar acá. Operar:
 * Operador y Jefatura, cualquiera; un técnico, solo las asignadas a su cuadrilla actual (leída de
 * la base, no de la sesión), aunque estén terminadas. Las fotos del incidente siguen a su OT; las
 * de un incidente sin OT, un técnico las ve si está en el historial (en espera de un tercero o
 * cerrado sin OT). Es el único lugar con estas reglas: las usan el detalle (y su {@code
 * puedeOperar}), las pausas, el inicio, el cierre, la toma, las fotos, y la ficha y el historial de
 * la instalación.
 */
@Component
@RequiredArgsConstructor
class AccesoOt {

  private final OrdenTrabajoRepository ordenTrabajoRepository;
  private final IncidenteRepository incidenteRepository;
  private final UsuarioService usuarioService;
  private final UsuarioActual usuarioActual;

  /** Para ver (detalle, fotos del cierre). 404 si no existe; 403 si {@link #puedeVer()} no deja. */
  OrdenTrabajo buscar(Long idOrdenTrabajo) {
    OrdenTrabajo ot = existente(ordenTrabajoRepository.findById(idOrdenTrabajo), idOrdenTrabajo);
    if (!puedeVer().test(ot)) {
      throw new AccessDeniedException("No podés ver esta OT.");
    }
    return ot;
  }

  /**
   * Para operar sin bloquear la fila (pausar, reanudar). 404 si no existe; 403 si es un técnico y
   * la OT no está asignada a su cuadrilla actual, aunque esté terminada.
   */
  OrdenTrabajo buscarParaOperar(Long idOrdenTrabajo) {
    return deSuCuadrilla(
        existente(ordenTrabajoRepository.findById(idOrdenTrabajo), idOrdenTrabajo));
  }

  /**
   * Como {@link #buscarParaOperar}, con la fila bloqueada hasta el fin de la transacción: dos
   * envíos a la vez sobre la misma OT se atienden de a uno.
   */
  OrdenTrabajo buscarParaModificar(Long idOrdenTrabajo) {
    return deSuCuadrilla(
        existente(ordenTrabajoRepository.findConBloqueoById(idOrdenTrabajo), idOrdenTrabajo));
  }

  /**
   * Las fotos del incidente (#85, HU-10). Operador y Jefatura, todas. Un técnico, las del incidente
   * cuya OT puede ver ({@link #puedeVer()}: cualquiera, #112); si el incidente no tiene OT, las de
   * los que entran al historial de la instalación (en espera de un tercero o cerrado sin OT), no
   * las de uno abierto. Quien llama ya verificó que el incidente existe.
   */
  void verificarIncidente(Long idIncidente) {
    if (!esTecnico()) {
      return;
    }
    boolean puede =
        ordenTrabajoRepository
            .findByIncidenteId(idIncidente)
            .map(ot -> puedeVer().test(ot))
            .orElseGet(() -> sinOtEnHistorial(idIncidente));
    if (!puede) {
      throw new AccessDeniedException("No podés ver las fotos de este incidente.");
    }
  }

  /**
   * La regla de {@link #buscar}, para marcar en una lista qué OTs puede abrir el usuario (ficha de
   * la instalación, HU-10). La cuadrilla del técnico se lee una sola vez.
   */
  Predicate<OrdenTrabajo> puedeVer() {
    BiPredicate<Long, EstadoOT> puedeVer = puedeVerPorCuadrillaYEstado();
    return ot -> puedeVer.test(ot.getIdCuadrilla(), ot.getEstado());
  }

  /**
   * Como {@link #puedeVer()}, por el id de la cuadrilla de la OT (null si no tiene) y su estado,
   * para las consultas que traen filas y no entidades (historial de la instalación, HU-10). Desde
   * #112, cualquier OT: un técnico también ve las en curso de otra cuadrilla, en solo lectura.
   */
  BiPredicate<Long, EstadoOT> puedeVerPorCuadrillaYEstado() {
    return (idCuadrilla, estado) -> true;
  }

  /**
   * La regla de {@link #buscarParaModificar} y {@link #buscarParaOperar}, sin buscar ni rechazar:
   * para que el detalle informe si el usuario puede operar la OT (#112). Operador y Jefatura,
   * cualquiera; un técnico, las asignadas a su cuadrilla actual. No mira el estado. La cuadrilla
   * del técnico se lee una sola vez.
   */
  Predicate<OrdenTrabajo> puedeOperar() {
    if (!esTecnico()) {
      return ot -> true;
    }
    Optional<Long> suCuadrilla = usuarioService.idCuadrillaDe(usuarioActual.id());
    return ot -> esDeLaCuadrilla(ot.getIdCuadrilla(), suCuadrilla);
  }

  private static OrdenTrabajo existente(Optional<OrdenTrabajo> encontrada, Long idOrdenTrabajo) {
    return encontrada.orElseThrow(
        () -> new NoEncontradoException("No existe la orden de trabajo " + idOrdenTrabajo + "."));
  }

  private boolean sinOtEnHistorial(Long idIncidente) {
    return incidenteRepository
        .findById(idIncidente)
        .map(Incidente::getEstado)
        .map(EstadoIncidente.SIN_OT_EN_HISTORIAL::contains)
        .orElse(false);
  }

  private OrdenTrabajo deSuCuadrilla(OrdenTrabajo ot) {
    if (!puedeOperar().test(ot)) {
      throw new AccessDeniedException("La OT no está asignada a tu cuadrilla.");
    }
    return ot;
  }

  private boolean esTecnico() {
    return usuarioActual.rol() == Rol.TECNICO;
  }

  private static boolean esDeLaCuadrilla(Long idCuadrillaOt, Optional<Long> suCuadrilla) {
    return idCuadrillaOt != null && suCuadrilla.map(idCuadrillaOt::equals).orElse(false);
  }
}
