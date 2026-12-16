package com.ciemsa.sigma.ot.application;

import com.ciemsa.sigma.ot.domain.FotosFaltantesException;
import com.ciemsa.sigma.ot.domain.MomentoFoto;
import com.ciemsa.sigma.ot.domain.OrdenTrabajo;
import com.ciemsa.sigma.ot.domain.ResultadoVerificacion;
import com.ciemsa.sigma.ot.infrastructure.OrdenTrabajoRepository;
import com.ciemsa.sigma.shared.seguridad.UsuarioActual;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Validar u observar una OT cerrada técnicamente (HU-09, CU-5): solo la Jefatura (lo exige el
 * controller). Desde qué estados se puede lo decide EstadoOT. La OT se bloquea, para que dos
 * personas no la validen y la observen a la vez.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class ValidacionOtService {

  private final OrdenTrabajoRepository ordenTrabajoRepository;
  private final AccesoOt accesoOt;
  private final UsuarioActual usuarioActual;
  private final Clock clock;
  private final ApplicationEventPublisher eventos;
  private final ArmadorDetalleOt armadorDetalleOt;

  /**
   * Cerrada técnicamente → Validada (paso 5). 3a: si al último cierre le falta la foto Antes o la
   * Después, 409 /errores/fotos-faltantes con {@code momentosFaltantes}, salvo que {@code
   * aceptarSinFotos} confirme que se valida igual. Si la OT no está cerrada, no hay fotos que
   * advertir ({@link ArmadorDetalleOt#fotosFaltantes} da vacía) y validar responde 400 con su
   * estado. 3b: sin una verificación «comunica», 409 /errores/verificacion-faltante salvo que venga
   * {@code motivoSinVerificacion}.
   */
  public DetalleOt validar(
      Long idOrdenTrabajo, boolean aceptarSinFotos, String motivoSinVerificacion) {
    OrdenTrabajo ot = accesoOt.buscarParaModificar(idOrdenTrabajo);
    Instant ahora = Instant.now(clock);
    if (!aceptarSinFotos) {
      List<MomentoFoto> faltantes = armadorDetalleOt.fotosFaltantes(ot);
      if (!faltantes.isEmpty()) {
        throw new FotosFaltantesException(faltantes);
      }
    }
    ot.validar(motivoSinVerificacion, ahora);
    return guardarYPublicar(ot, ahora);
  }

  /** 4a: Cerrada técnicamente → Asignada, a la misma cuadrilla, con el motivo (obligatorio). */
  public DetalleOt observar(Long idOrdenTrabajo, String motivo) {
    OrdenTrabajo ot = accesoOt.buscarParaModificar(idOrdenTrabajo);
    Instant ahora = Instant.now(clock);
    ot.observar(motivo, ahora);
    return guardarYPublicar(ot, ahora);
  }

  /**
   * 3b: el Operador o la Jefatura verifica desde el centro de monitoreo si el cruce comunica. «No
   * comunica» devuelve la OT a Asignada, a la misma cuadrilla.
   */
  public DetalleOt verificar(
      Long idOrdenTrabajo, ResultadoVerificacion resultado, String comentario) {
    OrdenTrabajo ot = accesoOt.buscarParaModificar(idOrdenTrabajo);
    Instant ahora = Instant.now(clock);
    ot.verificar(resultado, comentario, ahora);
    return guardarYPublicar(ot, ahora);
  }

  private DetalleOt guardarYPublicar(OrdenTrabajo ot, Instant ahora) {
    ordenTrabajoRepository.save(ot);
    ot.extraerEventos(usuarioActual.id()).forEach(eventos::publishEvent);
    return armadorDetalleOt.armar(ot, ahora);
  }
}
