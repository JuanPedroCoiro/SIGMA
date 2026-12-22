package com.ciemsa.sigma.pendientes;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ciemsa.sigma.TestcontainersConfiguration;
import com.ciemsa.sigma.activos.Instalacion;
import com.ciemsa.sigma.activos.InstalacionRepository;
import com.ciemsa.sigma.administracion.Cuadrilla;
import com.ciemsa.sigma.administracion.CuadrillaRepository;
import com.ciemsa.sigma.administracion.Usuario;
import com.ciemsa.sigma.administracion.UsuarioRepository;
import com.ciemsa.sigma.ot.domain.CierreTecnico;
import com.ciemsa.sigma.ot.domain.Incidente;
import com.ciemsa.sigma.ot.domain.OrdenTrabajo;
import com.ciemsa.sigma.ot.domain.OrigenIncidente;
import com.ciemsa.sigma.ot.domain.Prioridad;
import com.ciemsa.sigma.ot.domain.ReglaSLA;
import com.ciemsa.sigma.ot.domain.ResultadoVerificacion;
import com.ciemsa.sigma.ot.infrastructure.IncidenteRepository;
import com.ciemsa.sigma.ot.infrastructure.OrdenTrabajoRepository;
import com.ciemsa.sigma.ot.infrastructure.OrganismoRepository;
import com.ciemsa.sigma.ot.infrastructure.ReglaSlaRepository;
import com.ciemsa.sigma.shared.seguridad.Rol;
import com.ciemsa.sigma.shared.seguridad.UsuarioAutenticado;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * «Por verificar» (#167, HU-09, CU-5 3b) contra PostgreSQL. Las OTs son correctivas MEDIA de MTOP,
 * asignadas a Norte y llevadas con el dominio hasta el estado que pide cada test. La base de prueba
 * puede tener otras OTs: los asertos miran solo las de este test, salvo el del paginado, que usa
 * cierres de hace años para quedar primero.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class PorVerificarControllerTest {

  private static final String POR_VERIFICAR = "/api/v1/pendientes/por-verificar";
  private static final String HASH = "$2a$10$hashDePrueba";
  private static final CierreTecnico CIERRE =
      new CierreTecnico("Sin comunicación", "Se reinició el controlador", null);

  @Autowired private WebApplicationContext context;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private UsuarioRepository usuarioRepository;
  @Autowired private CuadrillaRepository cuadrillaRepository;
  @Autowired private InstalacionRepository instalacionRepository;
  @Autowired private OrganismoRepository organismoRepository;
  @Autowired private ReglaSlaRepository reglaSlaRepository;
  @Autowired private IncidenteRepository incidenteRepository;
  @Autowired private OrdenTrabajoRepository ordenTrabajoRepository;

  private MockMvc mvc;
  private final List<Long> usuarios = new ArrayList<>();
  private Long idInstalacion;
  private Cuadrilla norte;
  private UsuarioAutenticado operador;
  private UsuarioAutenticado jefatura;
  private UsuarioAutenticado tecnico;
  private UsuarioAutenticado encargadoStock;

  @BeforeEach
  void setUp() {
    mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    norte = cuadrillaRepository.save(Cuadrilla.crear("Cuadrilla Por Verificar Norte", null));
    operador = enSesion(guardarUsuario("operador.porverificar@ciemsa.com", Rol.OPERADOR, null));
    jefatura = enSesion(guardarUsuario("jefatura.porverificar@ciemsa.com", Rol.JEFATURA, null));
    tecnico = enSesion(guardarUsuario("tecnico.porverificar@ciemsa.com", Rol.TECNICO, norte));
    encargadoStock =
        enSesion(guardarUsuario("stock.porverificar@ciemsa.com", Rol.ENCARGADO_STOCK, null));
    Long mtop = organismoRepository.findByNombre("MTOP").orElseThrow().getId();
    idInstalacion =
        instalacionRepository
            .save(
                Instalacion.crear(
                    "TEST-PORVERIF-1",
                    "Cruce por verificar",
                    "Ruta 8",
                    new BigDecimal("-34.800000"),
                    new BigDecimal("-56.100000"),
                    mtop))
            .getId();
  }

  @AfterEach
  void tearDown() {
    String ordenesDeLaInstalacion =
        " (SELECT id_orden_trabajo FROM orden_trabajo WHERE id_instalacion = ?)";
    jdbc.update(
        "DELETE FROM pausa_ot WHERE id_orden_trabajo IN" + ordenesDeLaInstalacion, idInstalacion);
    jdbc.update(
        "DELETE FROM tramo_cuadrilla_ot WHERE id_orden_trabajo IN" + ordenesDeLaInstalacion,
        idInstalacion);
    jdbc.update("DELETE FROM orden_trabajo WHERE id_instalacion = ?", idInstalacion);
    jdbc.update("DELETE FROM incidente WHERE id_instalacion = ?", idInstalacion);
    jdbc.update("DELETE FROM instalacion WHERE id_instalacion = ?", idInstalacion);
    usuarios.forEach(usuarioRepository::deleteById);
    cuadrillaRepository.deleteById(norte.getId());
  }

  // --- Qué OTs entran ---

  @Test
  void deMonitoreoSinVerificar_apareceConSusDatos() throws Exception {
    OrdenTrabajo ot = guardarCerrada(OrigenIncidente.MONITOREO, Duration.ofHours(1));
    String fila = "$.contenido[?(@.id == %d)]".formatted(ot.getId());

    porVerificar(operador)
        .andExpect(status().isOk())
        .andExpect(jsonPath(fila + ".numero").value(contains(ot.getNumero())))
        .andExpect(jsonPath(fila + ".numeroIncidente").value(contains(numeroIncidente(ot))))
        .andExpect(jsonPath(fila + ".prioridad").value(contains("MEDIA")))
        .andExpect(jsonPath(fila + ".codigoInstalacion").value(contains("TEST-PORVERIF-1")))
        .andExpect(jsonPath(fila + ".nombreInstalacion").value(contains("Cruce por verificar")))
        .andExpect(
            jsonPath(fila + ".nombreCuadrilla").value(contains("Cuadrilla Por Verificar Norte")))
        .andExpect(jsonPath(fila + ".cerradaEn").value(hasSize(1)));
  }

  @Test
  void noAparecen_reclamoPreventivaVerificadaNiOtrosEstados() throws Exception {
    OrdenTrabajo reclamo = guardarCerrada(OrigenIncidente.RECLAMO_ORGANISMO, Duration.ofHours(1));
    OrdenTrabajo preventiva = guardarPreventivaCerrada();
    OrdenTrabajo comunica = guardarCerrada(OrigenIncidente.MONITOREO, Duration.ofHours(1));
    verificarConDominio(comunica, ResultadoVerificacion.COMUNICA);
    OrdenTrabajo noComunica = guardarCerrada(OrigenIncidente.MONITOREO, Duration.ofHours(1));
    verificarConDominio(noComunica, ResultadoVerificacion.NO_COMUNICA);
    OrdenTrabajo validada = guardarCerrada(OrigenIncidente.MONITOREO, Duration.ofHours(1));
    validada.validar("Sin enlace", Instant.now());
    ordenTrabajoRepository.save(validada);
    OrdenTrabajo enProceso = guardarOt(OrigenIncidente.MONITOREO, Instant.now(), null);

    ResultActions respuesta = porVerificar(operador).andExpect(status().isOk());
    for (OrdenTrabajo ot :
        List.of(reclamo, preventiva, comunica, noComunica, validada, enProceso)) {
      respuesta.andExpect(jsonPath("$.contenido[*].id").value(not(hasItem(ot.getId().intValue()))));
    }
  }

  @Test
  void observadaYVueltaACerrar_apareceDeNuevo() throws Exception {
    OrdenTrabajo ot = guardarCerrada(OrigenIncidente.MONITOREO, Duration.ofHours(2));
    Instant ahora = Instant.now();
    ot.verificar(ResultadoVerificacion.COMUNICA, null, ahora.minusSeconds(180));
    ot.observar("Falta la foto del después", ahora.minusSeconds(120));
    ot.iniciar(ahora.minusSeconds(60));
    ot.cerrarTecnicamente(CIERRE, UUID.randomUUID(), ahora);
    ordenTrabajoRepository.save(ot);

    porVerificar(operador)
        .andExpect(jsonPath("$.contenido[*].id").value(hasItem(ot.getId().intValue())));
  }

  /**
   * El guardián entre la consulta y el dominio: para cada origen, la OT está en la lista si y solo
   * si {@link OrdenTrabajo#requiereVerificacion(OrigenIncidente)}.
   */
  @ParameterizedTest
  @EnumSource(OrigenIncidente.class)
  void cadaOrigen_apareceSiYSoloSiRequiereVerificacion(OrigenIncidente origen) throws Exception {
    OrdenTrabajo ot = guardarCerrada(origen, Duration.ofHours(1));
    int id = ot.getId().intValue();

    porVerificar(operador)
        .andExpect(
            jsonPath("$.contenido[*].id")
                .value(OrdenTrabajo.requiereVerificacion(origen) ? hasItem(id) : not(hasItem(id))));
  }

  // --- Orden y paginado ---

  @Test
  void deLaQueEsperaHaceMasALaMasNueva() throws Exception {
    OrdenTrabajo nueva = guardarCerrada(OrigenIncidente.MONITOREO, Duration.ofHours(1));
    OrdenTrabajo vieja = guardarCerrada(OrigenIncidente.MONITOREO, Duration.ofHours(5));
    OrdenTrabajo media = guardarCerrada(OrigenIncidente.MONITOREO, Duration.ofHours(3));

    porVerificar(operador)
        .andExpect(
            jsonPath(
                    "$.contenido[?(@.id in [%d, %d, %d])].id"
                        .formatted(nueva.getId(), vieja.getId(), media.getId()))
                .value(
                    contains(
                        vieja.getId().intValue(),
                        media.getId().intValue(),
                        nueva.getId().intValue())));
  }

  @Test
  void paginado_respetaPaginaYTamanio() throws Exception {
    OrdenTrabajo segunda = guardarCerrada(OrigenIncidente.MONITOREO, Duration.ofDays(3650));
    OrdenTrabajo primera = guardarCerrada(OrigenIncidente.MONITOREO, Duration.ofDays(3651));

    pagina(0)
        .andExpect(jsonPath("$.contenido[*].id").value(contains(primera.getId().intValue())))
        .andExpect(jsonPath("$.pagina").value(0))
        .andExpect(jsonPath("$.tamanio").value(1))
        .andExpect(jsonPath("$.totalElementos").value(greaterThanOrEqualTo(2)));
    pagina(1).andExpect(jsonPath("$.contenido[*].id").value(contains(segunda.getId().intValue())));
  }

  // --- Permisos ---

  @Test
  void sinSesion_401() throws Exception {
    mvc.perform(get(POR_VERIFICAR)).andExpect(status().isUnauthorized());
  }

  @Test
  void operadorYJefatura_200() throws Exception {
    for (UsuarioAutenticado quien : List.of(operador, jefatura)) {
      porVerificar(quien).andExpect(status().isOk());
    }
  }

  @Test
  void tecnicoYEncargadoDeStock_403() throws Exception {
    for (UsuarioAutenticado quien : List.of(tecnico, encargadoStock)) {
      porVerificar(quien).andExpect(status().isForbidden());
    }
  }

  // --- Auxiliares ---

  private ResultActions porVerificar(UsuarioAutenticado quien) throws Exception {
    return mvc.perform(get(POR_VERIFICAR).param("size", "100").with(user(quien)));
  }

  private ResultActions pagina(int numero) throws Exception {
    return mvc.perform(
        get(POR_VERIFICAR)
            .param("page", String.valueOf(numero))
            .param("size", "1")
            .with(user(operador)));
  }

  /** Sobre la instancia recién guardada, que tiene el incidente cargado (fuera de sesión). */
  private void verificarConDominio(OrdenTrabajo ot, ResultadoVerificacion resultado) {
    ot.verificar(resultado, null, Instant.now());
    ordenTrabajoRepository.save(ot);
  }

  private String numeroIncidente(OrdenTrabajo ot) {
    return jdbc.queryForObject(
        "SELECT i.numero FROM incidente i JOIN orden_trabajo o ON o.id_incidente = i.id_incidente"
            + " WHERE o.id_orden_trabajo = ?",
        String.class,
        ot.getId());
  }

  /** De un incidente con ese origen, cerrada técnicamente hace {@code haceCuanto}. */
  private OrdenTrabajo guardarCerrada(OrigenIncidente origen, Duration haceCuanto) {
    Instant cerrada = Instant.now().minus(haceCuanto).truncatedTo(ChronoUnit.MICROS);
    return guardarOt(origen, cerrada.minus(Duration.ofHours(1)), cerrada);
  }

  /** Preventiva (sin incidente) asignada a Norte, iniciada y cerrada técnicamente. */
  private OrdenTrabajo guardarPreventivaCerrada() {
    Instant desde = Instant.now().minus(Duration.ofHours(2)).truncatedTo(ChronoUnit.MICROS);
    OrdenTrabajo nueva =
        OrdenTrabajo.preventiva(idInstalacion, "Limpieza del gabinete", LocalDate.now(), desde);
    nueva.asignar(norte.getId(), LocalDate.now(), desde);
    nueva.iniciar(desde.plusSeconds(60));
    nueva.cerrarTecnicamente(CIERRE, UUID.randomUUID(), desde.plus(Duration.ofHours(1)));
    return ordenTrabajoRepository.save(nueva);
  }

  /**
   * OT correctiva MEDIA de MTOP de un incidente con ese origen, generada en {@code generada},
   * asignada a Norte e iniciada; cerrada en {@code cerrada} si no es null.
   */
  private OrdenTrabajo guardarOt(OrigenIncidente origen, Instant generada, Instant cerrada) {
    Instant desde = generada.truncatedTo(ChronoUnit.MICROS);
    Long idCategoria =
        jdbc.queryForObject(
            "SELECT id_categoria_falla FROM categoria_falla WHERE nombre = 'Lámpara quemada'",
            Long.class);
    Incidente incidente =
        incidenteRepository.save(
            Incidente.registrar(
                idInstalacion,
                origen,
                idCategoria,
                Prioridad.MEDIA,
                "Cruce sin comunicación",
                operador.getId()));
    Long mtop = organismoRepository.findByNombre("MTOP").orElseThrow().getId();
    ReglaSLA regla =
        reglaSlaRepository.findByIdOrganismoAndPrioridad(mtop, Prioridad.MEDIA).orElseThrow();
    OrdenTrabajo nueva = incidente.generarOrdenCorrectiva(desde, regla);
    nueva.asignar(norte.getId(), LocalDate.now(), desde);
    nueva.iniciar(desde.plusSeconds(60));
    if (cerrada != null) {
      nueva.cerrarTecnicamente(CIERRE, UUID.randomUUID(), cerrada);
    }
    incidenteRepository.save(incidente);
    return ordenTrabajoRepository.save(nueva);
  }

  private Usuario guardarUsuario(String correo, Rol rol, Cuadrilla cuadrilla) {
    Usuario usuario =
        usuarioRepository.save(Usuario.crear(rol.name(), correo, HASH, rol, cuadrilla));
    usuarios.add(usuario.getId());
    return usuario;
  }

  /** El mismo objeto que arma el login, para simular una sesión iniciada. */
  private static UsuarioAutenticado enSesion(Usuario usuario) {
    return new UsuarioAutenticado(
        usuario.getId(),
        usuario.getCorreo(),
        usuario.getNombre(),
        usuario.getRol(),
        usuario.getCuadrilla() == null ? null : usuario.getCuadrilla().getId(),
        true,
        null,
        null);
  }
}
