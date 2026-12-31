package com.ciemsa.sigma.activos;

import com.ciemsa.sigma.activos.dto.InstalacionCandidata;
import com.ciemsa.sigma.activos.dto.InstalacionCercana;
import com.ciemsa.sigma.activos.dto.InstalacionFicha;
import com.ciemsa.sigma.activos.dto.InstalacionResponse;
import com.ciemsa.sigma.activos.dto.InstalacionResumen;
import com.ciemsa.sigma.activos.dto.NuevaInstalacion;
import com.ciemsa.sigma.shared.domain.NoEncontradoException;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class InstalacionService {

  private final InstalacionRepository instalacionRepository;

  /** Listado paginado (HU-02). */
  @Transactional(readOnly = true)
  public Page<InstalacionResponse> listar(Pageable pageable) {
    return instalacionRepository.findAll(pageable).map(InstalacionResponse::de);
  }

  /**
   * Las activas con sus coordenadas, para el mapa del registro de incidentes (HU-11, #70). Sin
   * paginar: la red tiene a lo sumo unos cientos de cruces. Si crece, la respuesta es agrupar los
   * marcadores en el mapa, no paginar.
   */
  @Transactional(readOnly = true)
  public List<InstalacionResponse> listarActivasParaMapa() {
    return instalacionRepository.findByActivaTrueOrderByCodigoAsc().stream()
        .map(InstalacionResponse::de)
        .toList();
  }

  /**
   * Búsqueda por código o nombre para elegir la instalación de un incidente (HU-03): solo las
   * activas, sin distinguir mayúsculas ni tildes.
   */
  @Transactional(readOnly = true)
  public Page<InstalacionResponse> buscarActivas(String texto, Pageable pageable) {
    return instalacionRepository
        .buscarActivas("%" + patronSinTildes(texto) + "%", pageable)
        .map(InstalacionResponse::de);
  }

  /** De esos ids, los que existen y están activos (HU-06: preventivas por lote). */
  @Transactional(readOnly = true)
  public Set<Long> idsActivas(Collection<Long> ids) {
    return instalacionRepository.findAllById(ids).stream()
        .filter(Instalacion::isActiva)
        .map(Instalacion::getId)
        .collect(Collectors.toSet());
  }

  /**
   * En minúsculas y sin tildes, con los comodines de LIKE escapados con {@code !} para buscarlos
   * como texto.
   */
  static String patronSinTildes(String texto) {
    return BusquedaPorPalabras.sinTildes(texto.strip())
        .replace("!", "!!")
        .replace("%", "!%")
        .replace("_", "!_");
  }

  /** La instalación, si existe y está activa (CU-1 3a). */
  @Transactional(readOnly = true)
  public Optional<InstalacionResumen> buscarActiva(Long id) {
    return instalacionRepository
        .findById(id)
        .filter(Instalacion::isActiva)
        .map(InstalacionResumen::de);
  }

  /** La instalación activa con su código y su nombre, para mostrarla a quien la elige (#184). */
  @Transactional(readOnly = true)
  public Optional<InstalacionResponse> buscarActivaParaElegir(Long id) {
    return instalacionRepository
        .findById(id)
        .filter(Instalacion::isActiva)
        .map(InstalacionResponse::de);
  }

  /**
   * Las activas que nombra un texto escrito por una persona (#184): por el código o, si no hay
   * ninguno, las que tienen todas sus palabras en el código, el nombre, la ruta o la dirección. En
   * memoria, como el mapa: la red tiene a lo sumo unos cientos de cruces.
   */
  @Transactional(readOnly = true)
  public List<InstalacionResponse> buscarPorTexto(String texto) {
    return respuestas(
        BusquedaPorPalabras.buscar(
            instalacionRepository.findByActivaTrueOrderByCodigoAsc(), texto));
  }

  /** Solo las activas cuyo código está escrito en el texto, con o sin guiones (#184). */
  @Transactional(readOnly = true)
  public List<InstalacionResponse> buscarPorCodigoEnTexto(String texto) {
    return respuestas(
        BusquedaPorPalabras.buscarPorCodigo(
            instalacionRepository.findByActivaTrueOrderByCodigoAsc(), texto));
  }

  /** Las activas a esa distancia o menos, de la más cercana a la más lejana (#184). */
  @Transactional(readOnly = true)
  public List<InstalacionCercana> activasCercanas(
      BigDecimal latitud, BigDecimal longitud, int distanciaMaximaMetros, int maximo) {
    return instalacionRepository.findByActivaTrueOrderByCodigoAsc().stream()
        .map(
            i ->
                new InstalacionCercana(
                    i.getId(), i.getCodigo(), i.getNombre(), i.metrosHasta(latitud, longitud)))
        .filter(cercana -> cercana.metros() <= distanciaMaximaMetros)
        .sorted(Comparator.comparingLong(InstalacionCercana::metros))
        .limit(maximo)
        .toList();
  }

  /** Todas las activas, para que la IA proponga una por la dirección del reclamo (#185). */
  @Transactional(readOnly = true)
  public List<InstalacionCandidata> candidatasActivas() {
    return instalacionRepository.findByActivaTrueOrderByCodigoAsc().stream()
        .map(i -> InstalacionCandidata.de(i, null))
        .toList();
  }

  /** Como {@link #activasCercanas}, con los datos que necesita la IA para proponer (#185). */
  @Transactional(readOnly = true)
  public List<InstalacionCandidata> candidatasCercanas(
      BigDecimal latitud, BigDecimal longitud, int distanciaMaximaMetros, int maximo) {
    return instalacionRepository.findByActivaTrueOrderByCodigoAsc().stream()
        .map(i -> InstalacionCandidata.de(i, i.metrosHasta(latitud, longitud)))
        .filter(candidata -> candidata.metros() <= distanciaMaximaMetros)
        .sorted(Comparator.comparingLong(InstalacionCandidata::metros))
        .limit(maximo)
        .toList();
  }

  /** Si las coordenadas caen en Uruguay, con margen. */
  public boolean enUruguay(BigDecimal latitud, BigDecimal longitud) {
    return Instalacion.dentroDeUruguay(latitud, longitud);
  }

  private static List<InstalacionResponse> respuestas(List<Instalacion> instalaciones) {
    return instalaciones.stream().map(InstalacionResponse::de).toList();
  }

  /**
   * Datos de la ficha (HU-10, CU-7). También las inactivas: su historial se sigue consultando.
   *
   * @throws NoEncontradoException si no existe
   */
  @Transactional(readOnly = true)
  public InstalacionFicha obtenerFicha(Long id) {
    return instalacionRepository
        .findById(id)
        .map(InstalacionFicha::de)
        .orElseThrow(() -> new NoEncontradoException("No existe la instalación " + id + "."));
  }

  /** De los códigos recibidos, los que ya tienen una instalación. */
  @Transactional(readOnly = true)
  public Set<String> codigosExistentes(Collection<String> codigos) {
    if (codigos.isEmpty()) return Set.of();
    return instalacionRepository.findCodigosExistentes(codigos);
  }

  public int crearTodas(List<NuevaInstalacion> nuevas, Long idOrganismo) {
    List<Instalacion> instalaciones =
        nuevas.stream()
            .map(
                n ->
                    Instalacion.crear(
                        n.codigo(),
                        n.nombre(),
                        n.rutaZona(),
                        n.latitud(),
                        n.longitud(),
                        idOrganismo))
            .toList();
    instalacionRepository.saveAll(instalaciones);
    return instalaciones.size();
  }
}
