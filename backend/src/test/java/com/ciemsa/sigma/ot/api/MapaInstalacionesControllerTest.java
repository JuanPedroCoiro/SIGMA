package com.ciemsa.sigma.ot.api;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.nullValue;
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
import com.ciemsa.sigma.ot.domain.MotivoPausa;
import com.ciemsa.sigma.ot.domain.OrdenTrabajo;
import com.ciemsa.sigma.ot.domain.OrigenIncidente;
import com.ciemsa.sigma.ot.domain.Prioridad;
import com.ciemsa.sigma.ot.domain.ReglaSLA;
import com.ciemsa.sigma.ot.infrastructure.IncidenteRepository;
import com.ciemsa.sigma.ot.infrastructure.OrdenTrabajoRepository;
import com.ciemsa.sigma.ot.infrastructure.OrganismoRepository;
import com.ciemsa.sigma.ot.infrastructure.ReglaSlaRepository;
import com.ciemsa.sigma.shared.seguridad.Rol;
import com.ciemsa.sigma.shared.seguridad.UsuarioAutenticado;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * Estado de las instalaciones para el mapa (#138, HU-11) contra PostgreSQL, con el Clock fijo para
 * probar el borde del vencimiento. OTs de MTOP con las reglas de datos de prueba (ALTA 8 h, MEDIA
 * 48 h). Cada caso tiene su instalación TEST-MAPA-*; la base compartida tiene otras, así que se
 * busca cada una por su código.
 */
@Import({TestcontainersConfiguration.class, MapaInstalacionesControllerTest.ConReloj.class})
@SpringBootTest
class MapaInstalacionesControllerTest {

  private static final String URL = "/api/v1/mapa/instalaciones";
  private static final String HASH = "$2a$10$hashDePrueba";
  private static final Instant AHORA = Instant.parse("2026-12-05T15:00:00Z");
  private static final LocalDate HOY = LocalDate.ofInstant(AHORA, ZoneOffset.UTC);

  @TestConfiguration
  static class ConReloj {
    @Bean
    @Primary
    Clock relojFijo() {
      return Clock.fixed(AHORA, ZoneOffset.UTC);
    }
  }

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
  private final List<Long> cuadrillas = new ArrayList<>();
  private final List<Long> instalaciones = new ArrayList<>();
  private Long mtop;
  private Long idCategoria;
  private Cuadrilla norte;
  private UsuarioAutenticado jefatura;
  private UsuarioAutenticado operador;
  private UsuarioAutenticado tecnico;

  @BeforeEach
  void setUp() {
    mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    norte = guardarCuadrilla("Cuadrilla Mapa Norte");
    jefatura = enSesion(guardarUsuario("Jefatura", "jefatura.mapa@ciemsa.com", Rol.JEFATURA, null));
    operador = enSesion(guardarUsuario("Operador", "operador.mapa@ciemsa.com", Rol.OPERADOR, null));
    tecnico = enSesion(guardarUsuario("Técnico", "tecnico.mapa@ciemsa.com", Rol.TECNICO, norte));
    mtop = organismoRepository.findByNombre("MTOP").orElseThrow().getId();
    idCategoria =
        jdbc.queryForObject(
            "SELECT id_categoria_falla FROM categoria_falla WHERE nombre = 'Lámpara quemada'",
            Long.class);
  }

  @AfterEach
  void tearDown() {
    for (Long id : instalaciones) {
      String ordenes = " (SELECT id_orden_trabajo FROM orden_trabajo WHERE id_instalacion = ?)";
      jdbc.update("DELETE FROM pausa_ot WHERE id_orden_trabajo IN" + ordenes, id);
      jdbc.update("DELETE FROM tramo_cuadrilla_ot WHERE id_orden_trabajo IN" + ordenes, id);
      jdbc.update("DELETE FROM orden_trabajo WHERE id_instalacion = ?", id);
      jdbc.update("DELETE FROM incidente WHERE id_instalacion = ?", id);
      jdbc.update("DELETE FROM instalacion WHERE id_instalacion = ?", id);
    }
    usuarios.forEach(usuarioRepository::deleteById);
    cuadrillas.forEach(cuadrillaRepository::deleteById);
  }

  // --- Un color por caso ---

  @Test
  void sinFallas_verde() throws Exception {
    guardarInstalacion("TEST-MAPA-VERDE");

    mapa(jefatura)
        .andExpect(status().isOk())
        .andExpect(jsonPath(campo("TEST-MAPA-VERDE", "color"), contains("VERDE")))
        .andExpect(jsonPath(campo("TEST-MAPA-VERDE", "fallasAbiertas"), contains(0)))
        .andExpect(jsonPath(campo("TEST-MAPA-VERDE", "proximoVencimiento"), contains(nullValue())));
  }

  @Test
  void otVencida_rojo() throws Exception {
    Long id = guardarInstalacion("TEST-MAPA-ROJO");
    guardarCorrectiva(id, Prioridad.ALTA, 10, true, ot -> {}); // venció hace 2 h

    mapa(jefatura)
        .andExpect(jsonPath(campo("TEST-MAPA-ROJO", "color"), contains("ROJO")))
        .andExpect(jsonPath(campo("TEST-MAPA-ROJO", "fallasAbiertas"), contains(1)))
        .andExpect(
            jsonPath(
                campo("TEST-MAPA-ROJO", "proximoVencimiento"),
                contains(AHORA.minus(Duration.ofHours(2)).toString())));
  }

  @Test
  void otEnPlazo_amarillo() throws Exception {
    Long id = guardarInstalacion("TEST-MAPA-AMARILLO");
    guardarCorrectiva(id, Prioridad.MEDIA, 1, true, ot -> {}); // vence en 47 h

    mapa(jefatura)
        .andExpect(jsonPath(campo("TEST-MAPA-AMARILLO", "color"), contains("AMARILLO")))
        .andExpect(
            jsonPath(
                campo("TEST-MAPA-AMARILLO", "proximoVencimiento"),
                contains(AHORA.plus(Duration.ofHours(47)).toString())));
  }

  @Test
  void otSinSlaDefinido_amarillo() throws Exception {
    Long id = guardarInstalacion("TEST-MAPA-SIN-SLA");
    guardarCorrectiva(id, Prioridad.MEDIA, 100, false, ot -> {});

    mapa(jefatura)
        .andExpect(jsonPath(campo("TEST-MAPA-SIN-SLA", "color"), contains("AMARILLO")))
        .andExpect(jsonPath(campo("TEST-MAPA-SIN-SLA", "fallasAbiertas"), contains(1)))
        .andExpect(
            jsonPath(campo("TEST-MAPA-SIN-SLA", "proximoVencimiento"), contains(nullValue())));
  }

  @Test
  void fechaLimiteIgualAAhora_todaviaNoVence_amarillo() throws Exception {
    Long id = guardarInstalacion("TEST-MAPA-BORDE");
    guardarCorrectiva(id, Prioridad.ALTA, 8, true, ot -> {}); // vence justo ahora

    mapa(jefatura)
        .andExpect(jsonPath(campo("TEST-MAPA-BORDE", "color"), contains("AMARILLO")))
        .andExpect(
            jsonPath(campo("TEST-MAPA-BORDE", "proximoVencimiento"), contains(AHORA.toString())));
  }

  @Test
  void incidenteEnEsperaDeTercero_gris() throws Exception {
    Long id = guardarInstalacion("TEST-MAPA-GRIS-INC");
    guardarIncidenteEnEspera(id);

    mapa(jefatura)
        .andExpect(jsonPath(campo("TEST-MAPA-GRIS-INC", "color"), contains("GRIS")))
        .andExpect(jsonPath(campo("TEST-MAPA-GRIS-INC", "fallasAbiertas"), contains(1)))
        .andExpect(
            jsonPath(campo("TEST-MAPA-GRIS-INC", "proximoVencimiento"), contains(nullValue())));
  }

  @Test
  void otEnPausaPorTercero_grisAunqueElLimiteHayaPasado() throws Exception {
    Long id = guardarInstalacion("TEST-MAPA-GRIS-OT");
    guardarCorrectiva(
        id,
        Prioridad.ALTA,
        10,
        true,
        ot -> ot.pausar(MotivoPausa.TERCERO, "UTE", operador.getId(), AHORA));

    mapa(jefatura)
        .andExpect(jsonPath(campo("TEST-MAPA-GRIS-OT", "color"), contains("GRIS")))
        .andExpect(
            jsonPath(campo("TEST-MAPA-GRIS-OT", "proximoVencimiento"), contains(nullValue())));
  }

  @Test
  void otEnPausaPorOtroMotivo_sigueCorriendo_rojo() throws Exception {
    Long id = guardarInstalacion("TEST-MAPA-MATERIALES");
    guardarCorrectiva(
        id,
        Prioridad.ALTA,
        10,
        true,
        ot -> ot.pausar(MotivoPausa.MATERIALES, null, operador.getId(), AHORA));

    mapa(jefatura).andExpect(jsonPath(campo("TEST-MAPA-MATERIALES", "color"), contains("ROJO")));
  }

  // --- Prioridad con varias fallas ---

  @Test
  void vencidaEnPlazoYEnEspera_ganaRojo() throws Exception {
    Long id = guardarInstalacion("TEST-MAPA-VARIAS-ROJO");
    guardarCorrectiva(id, Prioridad.MEDIA, 1, true, ot -> {});
    guardarCorrectiva(id, Prioridad.ALTA, 10, true, ot -> {});
    guardarIncidenteEnEspera(id);

    mapa(jefatura)
        .andExpect(jsonPath(campo("TEST-MAPA-VARIAS-ROJO", "color"), contains("ROJO")))
        .andExpect(jsonPath(campo("TEST-MAPA-VARIAS-ROJO", "fallasAbiertas"), contains(3)))
        .andExpect(
            jsonPath(
                campo("TEST-MAPA-VARIAS-ROJO", "proximoVencimiento"),
                contains(AHORA.minus(Duration.ofHours(2)).toString())));
  }

  @Test
  void enPlazoYEnEspera_ganaAmarillo() throws Exception {
    Long id = guardarInstalacion("TEST-MAPA-VARIAS-AMA");
    guardarIncidenteEnEspera(id);
    guardarCorrectiva(id, Prioridad.MEDIA, 1, true, ot -> {});

    mapa(jefatura)
        .andExpect(jsonPath(campo("TEST-MAPA-VARIAS-AMA", "color"), contains("AMARILLO")))
        .andExpect(jsonPath(campo("TEST-MAPA-VARIAS-AMA", "fallasAbiertas"), contains(2)));
  }

  // --- Lo que no colorea ---

  @Test
  void anuladaValidadaCerradaTecnicaYPreventiva_noColorean() throws Exception {
    Long id = guardarInstalacion("TEST-MAPA-NO-COLOREA");
    guardarCorrectiva(
        id, Prioridad.ALTA, 10, true, ot -> ot.anular("Duplicada", jefatura.getId(), AHORA));
    guardarCorrectiva(id, Prioridad.ALTA, 10, true, ot -> cerrar(ot));
    guardarCorrectiva(
        id,
        Prioridad.ALTA,
        10,
        true,
        ot -> {
          cerrar(ot);
          ot.validar("Sin enlace", AHORA);
        });
    ordenTrabajoRepository.save(
        OrdenTrabajo.preventiva(id, "Mantenimiento preventivo", HOY, AHORA));

    mapa(jefatura)
        .andExpect(jsonPath(campo("TEST-MAPA-NO-COLOREA", "color"), contains("VERDE")))
        .andExpect(jsonPath(campo("TEST-MAPA-NO-COLOREA", "fallasAbiertas"), contains(0)));
  }

  @Test
  void instalacionInactiva_noAparece() throws Exception {
    Long id = guardarInstalacion("TEST-MAPA-INACTIVA");
    guardarCorrectiva(id, Prioridad.ALTA, 10, true, ot -> {});
    jdbc.update("UPDATE instalacion SET activa = false WHERE id_instalacion = ?", id);

    mapa(jefatura)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[?(@.codigo == 'TEST-MAPA-INACTIVA')]", empty()));
  }

  @Test
  void cadaInstalacion_traeSusDatos() throws Exception {
    Long id = guardarInstalacion("TEST-MAPA-DATOS");

    mapa(operador)
        .andExpect(jsonPath(campo("TEST-MAPA-DATOS", "id"), contains(id.intValue())))
        .andExpect(jsonPath(campo("TEST-MAPA-DATOS", "nombre"), contains("Cruce TEST-MAPA-DATOS")))
        .andExpect(jsonPath(campo("TEST-MAPA-DATOS", "rutaZona"), contains("Ruta 1")))
        .andExpect(jsonPath(campo("TEST-MAPA-DATOS", "latitud"), contains(-34.78)))
        .andExpect(jsonPath(campo("TEST-MAPA-DATOS", "longitud"), contains(-56.25)));
  }

  // --- Permisos ---

  @Test
  void jefaturaOperadorYTecnico_loVen() throws Exception {
    mapa(jefatura).andExpect(status().isOk());
    mapa(operador).andExpect(status().isOk());
    mapa(tecnico).andExpect(status().isOk());
  }

  @Test
  void encargadoDeStock_devuelve403() throws Exception {
    UsuarioAutenticado encargado =
        enSesion(guardarUsuario("Encargado", "stock.mapa@ciemsa.com", Rol.ENCARGADO_STOCK, null));

    mapa(encargado).andExpect(status().isForbidden());
  }

  @Test
  void sinSesion_devuelve401() throws Exception {
    mvc.perform(get(URL))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.type").value("/errores/sin-sesion"));
  }

  // --- Ayudas ---

  private ResultActions mapa(UsuarioAutenticado quien) throws Exception {
    return mvc.perform(get(URL).with(user(quien)));
  }

  /** JsonPath de un campo de esa instalación: devuelve una lista de un elemento. */
  private static String campo(String codigo, String campo) {
    return "$[?(@.codigo == '" + codigo + "')]." + campo;
  }

  private void cerrar(OrdenTrabajo ot) {
    ot.asignar(norte.getId(), HOY, AHORA);
    ot.iniciar(AHORA);
    ot.cerrarTecnicamente(
        new CierreTecnico("Diagnóstico", "Solución", null), UUID.randomUUID(), AHORA);
  }

  private Long guardarInstalacion(String codigo) {
    Long id =
        instalacionRepository
            .save(
                Instalacion.crear(
                    codigo,
                    "Cruce " + codigo,
                    "Ruta 1",
                    new BigDecimal("-34.780000"),
                    new BigDecimal("-56.250000"),
                    mtop))
            .getId();
    instalaciones.add(id);
    return id;
  }

  private Cuadrilla guardarCuadrilla(String nombre) {
    Cuadrilla cuadrilla = cuadrillaRepository.save(Cuadrilla.crear(nombre, null));
    cuadrillas.add(cuadrilla.getId());
    return cuadrilla;
  }

  private Incidente registrar(Long instalacion, Prioridad prioridad) {
    return Incidente.registrar(
        instalacion,
        OrigenIncidente.MONITOREO,
        idCategoria,
        prioridad,
        "Falla de prueba",
        operador.getId());
  }

  private void guardarIncidenteEnEspera(Long instalacion) {
    Incidente incidente = registrar(instalacion, Prioridad.MEDIA);
    incidente.ponerEnEsperaDeTercero("UTE", "Corte de energía");
    incidenteRepository.save(incidente);
  }

  /** Correctiva de MTOP con el SLA iniciado hace {@code horasAtras} horas y llevada a su estado. */
  private OrdenTrabajo guardarCorrectiva(
      Long instalacion,
      Prioridad prioridad,
      int horasAtras,
      boolean conSla,
      Consumer<OrdenTrabajo> ajuste) {
    Incidente incidente = incidenteRepository.save(registrar(instalacion, prioridad));
    ReglaSLA regla =
        conSla
            ? reglaSlaRepository.findByIdOrganismoAndPrioridad(mtop, prioridad).orElseThrow()
            : null;
    OrdenTrabajo ot =
        incidente.generarOrdenCorrectiva(AHORA.minus(Duration.ofHours(horasAtras)), regla);
    ajuste.accept(ot);
    incidenteRepository.save(incidente);
    return ordenTrabajoRepository.save(ot);
  }

  private Usuario guardarUsuario(String nombre, String correo, Rol rol, Cuadrilla cuadrilla) {
    Usuario usuario = usuarioRepository.save(Usuario.crear(nombre, correo, HASH, rol, cuadrilla));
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
