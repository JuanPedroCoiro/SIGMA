package com.ciemsa.sigma.ot.application;

import com.ciemsa.sigma.ot.domain.TipoVideo;
import com.ciemsa.sigma.ot.domain.VideoIncidente;
import com.ciemsa.sigma.ot.domain.VideoIncidenteAgregado;
import com.ciemsa.sigma.ot.domain.VideoYaCargadoException;
import com.ciemsa.sigma.ot.infrastructure.IncidenteRepository;
import com.ciemsa.sigma.ot.infrastructure.VideoIncidenteRepository;
import com.ciemsa.sigma.shared.archivos.AlmacenArchivos;
import com.ciemsa.sigma.shared.archivos.ArchivosDeLaTransaccion;
import com.ciemsa.sigma.shared.domain.NoEncontradoException;
import com.ciemsa.sigma.shared.seguridad.UsuarioActual;
import java.time.Clock;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * El video de un incidente (#119): opcional, uno solo, MP4/MOV/WEBM de hasta 50 MB, reconocido por
 * el contenido. Lo ven los mismos que ven las fotos del incidente, con la misma regla ({@link
 * AccesoOt#verificarIncidente}).
 */
@Service
@RequiredArgsConstructor
@Transactional
public class VideoIncidenteService {

  private final IncidenteRepository incidenteRepository;
  private final VideoIncidenteRepository videoIncidenteRepository;
  private final AlmacenArchivos almacenArchivos;
  private final UsuarioActual usuarioActual;
  private final AccesoOt accesoOt;
  private final Clock clock;
  private final ApplicationEventPublisher eventos;

  /**
   * Bloquea el incidente antes de ver si ya tiene video: una subida simultánea espera a esta y
   * recibe el 409. Si la transacción no se confirma, se borra el archivo (#102).
   */
  public VideoIncidente subir(Long idIncidente, VideoNuevo video) {
    incidenteRepository
        .findConBloqueoById(idIncidente)
        .orElseThrow(
            () -> new NoEncontradoException("No existe el incidente " + idIncidente + "."));
    if (videoIncidenteRepository.existsByIdIncidente(idIncidente)) {
      throw new VideoYaCargadoException();
    }
    TipoVideo tipo = video.validar();

    var guardados = ArchivosDeLaTransaccion.borrarSiVuelveAtras(almacenArchivos);
    String ubicacion = almacenArchivos.guardar(video.contenido(), tipo.extension());
    guardados.anotar(ubicacion);
    VideoIncidente subido =
        videoIncidenteRepository.saveAndFlush(
            VideoIncidente.nuevo(
                idIncidente,
                video.nombreOriginal(),
                tipo,
                video.contenido().length,
                ubicacion,
                usuarioActual.id()));
    // Bitácora, en la misma transacción: si la subida vuelve atrás, no queda registro.
    eventos.publishEvent(
        new VideoIncidenteAgregado(
            idIncidente, subido.getId(), usuarioActual.id(), Instant.now(clock)));
    return subido;
  }

  /**
   * 404 si el incidente no existe; 403 si es un técnico que no puede verlo ({@link
   * AccesoOt#verificarIncidente}); 404 si el incidente no tiene video.
   */
  @Transactional(readOnly = true)
  public VideoIncidente datos(Long idIncidente) {
    if (!incidenteRepository.existsById(idIncidente)) {
      throw new NoEncontradoException("No existe el incidente " + idIncidente + ".");
    }
    accesoOt.verificarIncidente(idIncidente);
    return videoIncidenteRepository
        .findByIdIncidente(idIncidente)
        .orElseThrow(() -> new NoEncontradoException("El incidente no tiene video."));
  }

  /** Como {@link #datos}, con el contenido para devolverlo. */
  @Transactional(readOnly = true)
  public ArchivoVideo archivo(Long idIncidente) {
    VideoIncidente video = datos(idIncidente);
    return new ArchivoVideo(video, almacenArchivos.recurso(video.getUbicacion()));
  }
}
