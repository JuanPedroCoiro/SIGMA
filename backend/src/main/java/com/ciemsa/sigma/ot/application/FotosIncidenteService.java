package com.ciemsa.sigma.ot.application;

import com.ciemsa.sigma.ot.domain.Adjunto;
import com.ciemsa.sigma.ot.domain.DemasiadasFotosException;
import com.ciemsa.sigma.ot.domain.FotoInvalidaException;
import com.ciemsa.sigma.ot.domain.FotosIncidenteAgregadas;
import com.ciemsa.sigma.ot.infrastructure.AdjuntoRepository;
import com.ciemsa.sigma.ot.infrastructure.IncidenteRepository;
import com.ciemsa.sigma.shared.archivos.AlmacenArchivos;
import com.ciemsa.sigma.shared.archivos.ArchivosDeLaTransaccion;
import com.ciemsa.sigma.shared.archivos.TipoImagen;
import com.ciemsa.sigma.shared.domain.NoEncontradoException;
import com.ciemsa.sigma.shared.seguridad.UsuarioActual;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Fotos de un incidente (#71): opcionales, hasta 3, JPG/PNG/WEBP de hasta 10 MB cada una. El tipo
 * se reconoce por el contenido. Los archivos van a AlmacenArchivos; en la base, sus datos.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class FotosIncidenteService {

  public static final int MAXIMO_POR_INCIDENTE = 3;
  public static final long TAMANIO_MAXIMO = FotoNueva.TAMANIO_MAXIMO;

  private final IncidenteRepository incidenteRepository;
  private final AdjuntoRepository adjuntoRepository;
  private final AlmacenArchivos almacenArchivos;
  private final UsuarioActual usuarioActual;
  private final AccesoOt accesoOt;
  private final Clock clock;
  private final ApplicationEventPublisher eventos;

  /**
   * Valida todas antes de guardar ninguna: o se suben todas o ninguna. Si la transacción no se
   * confirma (falla algo después de guardar archivos, o el commit), se borran, para no dejar
   * archivos sin su fila en la base (#102). Bloquea el incidente antes de contar: una subida
   * simultánea espera a esta y cuenta las que ya quedaron.
   */
  public List<Adjunto> subir(Long idIncidente, List<FotoNueva> fotos) {
    incidenteRepository
        .findConBloqueoById(idIncidente)
        .orElseThrow(
            () -> new NoEncontradoException("No existe el incidente " + idIncidente + "."));
    if (fotos.isEmpty()) {
      throw new FotoInvalidaException("Elegí al menos una foto.");
    }
    long yaTiene = adjuntoRepository.countByIdIncidente(idIncidente);
    if (yaTiene + fotos.size() > MAXIMO_POR_INCIDENTE) {
      throw new DemasiadasFotosException(MAXIMO_POR_INCIDENTE, yaTiene);
    }
    List<TipoImagen> tipos = fotos.stream().map(FotoNueva::validar).toList();

    var guardadas = ArchivosDeLaTransaccion.borrarSiVuelveAtras(almacenArchivos);
    List<Adjunto> adjuntos = new ArrayList<>();
    for (int i = 0; i < fotos.size(); i++) {
      FotoNueva foto = fotos.get(i);
      TipoImagen tipo = tipos.get(i);
      String ubicacion = almacenArchivos.guardar(foto.contenido(), tipo.extension());
      guardadas.anotar(ubicacion);
      adjuntos.add(
          Adjunto.fotoDeIncidente(
              idIncidente,
              foto.nombreOriginal(),
              tipo,
              foto.contenido().length,
              ubicacion,
              usuarioActual.id()));
    }
    List<Adjunto> subidas = adjuntoRepository.saveAllAndFlush(adjuntos);
    // Bitácora (#127), en la misma transacción: si la subida vuelve atrás, no queda registro.
    eventos.publishEvent(
        new FotosIncidenteAgregadas(
            idIncidente,
            subidas.stream().map(Adjunto::getId).toList(),
            usuarioActual.id(),
            Instant.now(clock)));
    return subidas;
  }

  /**
   * 404 si el incidente no existe; 403 si es un técnico que no puede verlas ({@link
   * AccesoOt#verificarIncidente}).
   */
  @Transactional(readOnly = true)
  public List<Adjunto> listar(Long idIncidente) {
    exigirIncidente(idIncidente);
    accesoOt.verificarIncidente(idIncidente);
    return adjuntoRepository.findByIdIncidenteOrderByCreadoEnAscIdAsc(idIncidente);
  }

  /**
   * 404 si el incidente no existe; 403 si es un técnico que no puede verlas ({@link
   * AccesoOt#verificarIncidente}); 404 si la foto no existe o es de otro incidente. Mismo orden que
   * {@link #listar}.
   */
  @Transactional(readOnly = true)
  public ArchivoFoto leer(Long idIncidente, Long idFoto) {
    exigirIncidente(idIncidente);
    accesoOt.verificarIncidente(idIncidente);
    Adjunto adjunto =
        adjuntoRepository
            .findByIdAndIdIncidente(idFoto, idIncidente)
            .orElseThrow(() -> new NoEncontradoException("No existe la foto " + idFoto + "."));
    return new ArchivoFoto(adjunto, almacenArchivos.leer(adjunto.getUbicacion()));
  }

  private void exigirIncidente(Long idIncidente) {
    if (!incidenteRepository.existsById(idIncidente)) {
      throw new NoEncontradoException("No existe el incidente " + idIncidente + ".");
    }
  }
}
