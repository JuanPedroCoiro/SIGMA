package com.ciemsa.sigma.reclamos.application;

import com.ciemsa.sigma.activos.InstalacionService;
import com.ciemsa.sigma.activos.dto.InstalacionCandidata;
import com.ciemsa.sigma.ot.application.CategoriaFallaService;
import com.ciemsa.sigma.ot.domain.CategoriaFalla;
import com.ciemsa.sigma.reclamos.domain.ConsultaPropuesta;
import com.ciemsa.sigma.reclamos.domain.ConsultaPropuesta.Candidata;
import com.ciemsa.sigma.reclamos.domain.EstadoReclamo;
import com.ciemsa.sigma.reclamos.domain.Reclamo;
import com.ciemsa.sigma.reclamos.domain.RespuestaModelo;
import com.ciemsa.sigma.reclamos.infrastructure.ReclamoRepository;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * La categoría y la instalación que propone la IA para un reclamo confirmado (RF-32, CU-23, #185).
 * Es una sugerencia para el Operador: nunca se aplica sola, y si algo falla el reclamo queda sin
 * propuesta.
 *
 * <p>No abre transacciones: las lecturas y el guardado corren cada uno en la suya, corta, y el
 * modelo se llama entre medio.
 */
@Slf4j
@Service
class PropuestaReclamoService {

  static final int MAXIMO_CERCANAS = 10;

  /** Con más activas no se propone instalación solo por la dirección. */
  static final int MAXIMO_POR_DIRECCION = 100;

  private final ReclamoRepository reclamos;
  private final CategoriaFallaService categorias;
  private final InstalacionService instalaciones;
  private final ClienteModelo modelo;
  private final LectorRespuestaModelo lector;
  private final Clock clock;
  private final int distanciaMaxima;

  PropuestaReclamoService(
      ReclamoRepository reclamos,
      CategoriaFallaService categorias,
      InstalacionService instalaciones,
      ClienteModelo modelo,
      LectorRespuestaModelo lector,
      Clock clock,
      @Value("${sigma.reclamos.distancia-maxima-metros}") int distanciaMaxima) {
    this.reclamos = reclamos;
    this.categorias = categorias;
    this.instalaciones = instalaciones;
    this.modelo = modelo;
    this.lector = lector;
    this.clock = clock;
    this.distanciaMaxima = distanciaMaxima;
  }

  void proponer(Long idReclamo) {
    Reclamo reclamo = reclamos.findById(idReclamo).orElseThrow();
    if (reclamo.getEstado() != EstadoReclamo.POR_REVISAR) {
      return; // el Operador ya decidió: no se gasta una llamada
    }
    List<CategoriaFalla> activas = categorias.listarActivas();
    List<InstalacionCandidata> candidatas = candidatas(reclamo);
    if (activas.isEmpty() && candidatas.isEmpty()) {
      return;
    }
    ConsultaPropuesta consulta = consulta(reclamo, activas, candidatas);
    Optional<RespuestaModelo> respuesta = modelo.llamar("proponer", m -> m.proponer(consulta));
    if (respuesta.isEmpty()) {
      return; // el motivo ya quedó en el log
    }
    Optional<PropuestaModelo> propuesta = lector.leerPropuesta(respuesta.get().json());
    if (propuesta.isEmpty()) {
      log.warn(
          "El modelo de IA dio una respuesta inválida: el reclamo {} queda sin propuesta",
          idReclamo);
      return;
    }
    guardar(
        idReclamo,
        enviada(propuesta.get().categoria(), activas, CategoriaFalla::getNombre)
            .map(CategoriaFalla::getId)
            .orElse(null),
        enviada(propuesta.get().codigoInstalacion(), candidatas, InstalacionCandidata::codigo)
            .map(InstalacionCandidata::id)
            .orElse(null));
  }

  private void guardar(Long idReclamo, Long idCategoria, Long idInstalacion) {
    if (idCategoria == null && idInstalacion == null) {
      log.info("Reclamo {}: la IA no propuso ni categoría ni instalación", idReclamo);
      return;
    }
    boolean guardada =
        reclamos.guardarPropuesta(idReclamo, idCategoria, idInstalacion, clock.instant()) == 1;
    if (guardada) {
      log.info(
          "Reclamo {}: propuesta guardada (idCategoriaFalla={}, idInstalacion={})",
          idReclamo,
          idCategoria,
          idInstalacion);
    } else {
      log.info("Reclamo {}: ya no está por revisar, la propuesta no se guarda", idReclamo);
    }
  }

  /**
   * Solo si la persona no indicó la instalación y escribió una dirección. Con la ubicación sola no
   * hay nada que proponer: la conversación ya le ofreció las cercanas y tocó «Ninguna de estas», o
   * no había ninguna.
   */
  private List<InstalacionCandidata> candidatas(Reclamo reclamo) {
    if (reclamo.getIdInstalacion() != null || reclamo.getDireccion() == null) {
      return List.of();
    }
    if (reclamo.getLatitud() != null) {
      return instalaciones.candidatasCercanas(
          reclamo.getLatitud(), reclamo.getLongitud(), distanciaMaxima, MAXIMO_CERCANAS);
    }
    List<InstalacionCandidata> todas = instalaciones.candidatasActivas();
    return todas.size() <= MAXIMO_POR_DIRECCION ? todas : List.of();
  }

  private static ConsultaPropuesta consulta(
      Reclamo reclamo, List<CategoriaFalla> categorias, List<InstalacionCandidata> candidatas) {
    return new ConsultaPropuesta(
        EnmascaradorDatosPersonales.tapar(reclamo.getDescripcion()),
        reclamo.getDireccion() == null
            ? null
            : EnmascaradorDatosPersonales.tapar(reclamo.getDireccion()),
        categorias.stream().map(CategoriaFalla::getNombre).toList(),
        candidatas.stream()
            .map(c -> new Candidata(c.codigo(), c.nombre(), c.ruta(), c.direccion(), c.metros()))
            .toList());
  }

  /**
   * La que nombró el modelo, solo si es una de las que se le mandaron. Puede cambiar mayúsculas.
   */
  private static <T> Optional<T> enviada(
      String nombre, List<T> enviadas, Function<T, String> nombreDe) {
    return enviadas.stream().filter(e -> nombreDe.apply(e).equalsIgnoreCase(nombre)).findFirst();
  }
}
