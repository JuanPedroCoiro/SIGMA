package com.ciemsa.sigma.reclamos.application;

import com.ciemsa.sigma.ot.application.FotoNueva;
import com.ciemsa.sigma.ot.application.FotosIncidenteService;
import com.ciemsa.sigma.ot.application.IncidenteConOt;
import com.ciemsa.sigma.ot.application.IncidenteService;
import com.ciemsa.sigma.ot.application.RegistrarIncidenteCommand;
import com.ciemsa.sigma.ot.domain.Incidente;
import com.ciemsa.sigma.reclamos.domain.MotivoDescarte;
import com.ciemsa.sigma.reclamos.domain.PropuestaIa;
import com.ciemsa.sigma.reclamos.domain.Reclamo;
import com.ciemsa.sigma.reclamos.domain.ReclamoConvertido;
import com.ciemsa.sigma.reclamos.domain.ReclamoDescartado;
import com.ciemsa.sigma.reclamos.infrastructure.FotoReclamoRepository;
import com.ciemsa.sigma.reclamos.infrastructure.ReclamoRepository;
import com.ciemsa.sigma.shared.archivos.AlmacenArchivos;
import com.ciemsa.sigma.shared.domain.NoEncontradoException;
import com.ciemsa.sigma.shared.seguridad.UsuarioActual;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Lo que decide el Operador sobre un reclamo por revisar (HU-23, CU-23 pasos 11 y 12). */
@Service
@RequiredArgsConstructor
@Transactional
public class DecisionReclamoService {

  private final ReclamoRepository reclamos;
  private final IncidenteService incidentes;
  private final FotosIncidenteService fotosIncidente;
  private final FotoReclamoRepository fotos;
  private final AlmacenArchivos almacenArchivos;
  private final UsuarioActual usuarioActual;
  private final Clock clock;
  private final ApplicationEventPublisher eventos;

  /** CU-23 pasos 11 y 12: genera el incidente (CU-1) y enlaza el reclamo, o no hace nada. */
  public IncidenteConOt convertir(Long idReclamo, RegistrarIncidenteCommand comando) {
    Reclamo reclamo = buscar(idReclamo);
    reclamo.exigirConvertible();
    IncidenteConOt resultado = incidentes.registrarDesdeReclamo(comando);
    Incidente incidente = resultado.incidente();
    pasarFotos(idReclamo, incidente.getId());
    Instant ahora = Instant.now(clock);
    reclamo.convertir(incidente.getId(), usuarioActual.id(), ahora);
    eventos.publishEvent(
        new ReclamoConvertido(
            reclamo.getId(),
            incidente.getId(),
            PropuestaIa.de(reclamo),
            incidente.getIdCategoriaFalla(),
            incidente.getIdInstalacion(),
            usuarioActual.id(),
            ahora));
    eventos.publishEvent(
        new AvisoConversion(
            reclamo.getCanal(),
            reclamo.getIdChat(),
            reclamo.getId(),
            reclamo.getNumero(),
            incidente.getNumero()));
    return resultado;
  }

  /** CU-23 11a: no genera incidente. */
  public void descartar(Long idReclamo, MotivoDescarte motivo, String detalle) {
    Reclamo reclamo = buscar(idReclamo);
    Instant ahora = Instant.now(clock);
    reclamo.descartar(motivo, detalle, usuarioActual.id(), ahora);
    eventos.publishEvent(
        new ReclamoDescartado(
            reclamo.getId(),
            reclamo.getMotivoDescarte(),
            reclamo.getDetalleDescarte(),
            PropuestaIa.de(reclamo),
            usuarioActual.id(),
            ahora));
  }

  /** Copia las fotos del reclamo al incidente; las del reclamo quedan como estaban. */
  private void pasarFotos(Long idReclamo, Long idIncidente) {
    List<FotoNueva> copias =
        fotos.findByIdReclamoOrderByCreadoEnAscIdAsc(idReclamo).stream()
            .map(
                foto ->
                    new FotoNueva(
                        "reclamo-" + foto.getId() + "." + foto.getTipo().extension(),
                        almacenArchivos.leer(foto.getUbicacion())))
            .toList();
    if (!copias.isEmpty()) {
      fotosIncidente.subir(idIncidente, copias);
    }
  }

  private Reclamo buscar(Long idReclamo) {
    return reclamos
        .findById(idReclamo)
        .orElseThrow(() -> new NoEncontradoException("No existe el reclamo " + idReclamo + "."));
  }
}
