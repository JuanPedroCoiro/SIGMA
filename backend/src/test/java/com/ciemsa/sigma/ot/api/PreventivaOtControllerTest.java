package com.ciemsa.sigma.ot.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ciemsa.sigma.TestcontainersConfiguration;
import com.ciemsa.sigma.activos.Instalacion;
import com.ciemsa.sigma.activos.InstalacionRepository;
import com.ciemsa.sigma.administracion.Cuadrilla;
import com.ciemsa.sigma.administracion.CuadrillaRepository;
import com.ciemsa.sigma.administracion.Usuario;
import com.ciemsa.sigma.administracion.UsuarioRepository;
import com.ciemsa.sigma.ot.domain.OrdenAsignada;
import com.ciemsa.sigma.ot.domain.OrdenGenerada;
import com.ciemsa.sigma.ot.domain.TipoOT;
import com.ciemsa.sigma.ot.infrastructure.OrganismoRepository;
import com.ciemsa.sigma.shared.seguridad.Rol;
import com.ciemsa.sigma.shared.seguridad.UsuarioAutenticado;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * Programar OTs preventivas (#134, HU-06) contra PostgreSQL: alta individual, por lote y con
 * asignación, todo o nada, y permisos. Las instalaciones TEST-PREV-1 y TEST-PREV-2 están activas;
 * TEST-PREV-INACTIVA, no.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@RecordApplicationEvents
class PreventivaOtControllerTest {

  private static final String PREVENTIVAS = "/api/v1/ordenes/preventivas";
  private static final String HASH = "$2a$10$hashDePrueba";
  private static final String TRABAJO = "Limpieza y ajuste del gabinete";

  /** «Hoy» como lo calcula el servicio: en Montevideo. */
  private static final ZoneId MONTEVIDEO = ZoneId.of("America/Montevideo");

  @Autowired private WebApplicationContext context;
  @Autowired private ApplicationEvents eventos;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private UsuarioRepository usuarioRepository;
  @Autowired private CuadrillaRepository cuadrillaRepository;
  @Autowired private InstalacionRepository instalacionRepository;
  @Autowired private OrganismoRepository organismoRepository;

  private MockMvc mvc;
  private final List<Long> usuarios = new ArrayList<>();
  private final List<Long> instalaciones = new ArrayList<>();
  private LocalDate hoy;
  private Long mtop;
  private Long primera;
  private Long segunda;
  private Long inactiva;
  private Cuadrilla norte;
  private UsuarioAutenticado jefatura;
  private UsuarioAutenticado operador;
  private UsuarioAutenticado tecnico;

  @BeforeEach
  void setUp() {
    mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    hoy = LocalDate.now(MONTEVIDEO);
    norte = cuadrillaRepository.save(Cuadrilla.crear("Cuadrilla Preventivas Norte", null));
    jefatura =
        enSesion(guardarUsuario("Jefatura", "jefatura.preventivas@ciemsa.com", Rol.JEFATURA, null));
    operador =
        enSesion(guardarUsuario("Operador", "operador.preventivas@ciemsa.com", Rol.OPERADOR, null));
    tecnico =
        enSesion(guardarUsuario("Técnico", "tecnico.preventivas@ciemsa.com", Rol.TECNICO, norte));
    mtop = organismoRepository.findByNombre("MTOP").orElseThrow().getId();
    primera = guardarInstalacion("TEST-PREV-1");
    segunda = guardarInstalacion("TEST-PREV-2");
    inactiva = guardarInstalacion("TEST-PREV-INACTIVA");
    jdbc.update("UPDATE instalacion SET activa = false WHERE id_instalacion = ?", inactiva);
  }

  @AfterEach
  void tearDown() {
    for (Long idInstalacion : instalaciones) {
      jdbc.update(
          "DELETE FROM tramo_cuadrilla_ot WHERE id_orden_trabajo IN"
              + " (SELECT id_orden_trabajo FROM orden_trabajo WHERE id_instalacion = ?)",
          idInstalacion);
      jdbc.update("DELETE FROM orden_trabajo WHERE id_instalacion = ?", idInstalacion);
      jdbc.update("DELETE FROM instalacion WHERE id_instalacion = ?", idInstalacion);
    }
    usuarios.forEach(usuarioRepository::deleteById);
    cuadrillaRepository.deleteById(norte.getId());
  }

  // --- Alta ---

  @Test
  void unaInstalacion_201PendienteSinIncidenteNiSla() throws Exception {
    programar(jefatura, List.of(primera), TRABAJO, hoy.plusDays(7), null, null)
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].tipo").value("PREVENTIVA"))
        .andExpect(jsonPath("$[0].estado").value("PENDIENTE"))
        .andExpect(jsonPath("$[0].instalacion.codigo").value("TEST-PREV-1"))
        .andExpect(jsonPath("$[0].descripcion").value(TRABAJO))
        .andExpect(jsonPath("$[0].fechaPrevista").value(hoy.plusDays(7).toString()))
        .andExpect(jsonPath("$[0].incidente", nullValue()))
        .andExpect(jsonPath("$[0].cuadrilla", nullValue()))
        .andExpect(jsonPath("$[0].fechaEjecucion", nullValue()))
        .andExpect(jsonPath("$[0].fechaLimite", nullValue()))
        .andExpect(jsonPath("$[0].slaDefinido").value(false));

    Long idOt = otsDe(primera).getFirst();
    mvc.perform(get("/api/v1/ordenes/{id}", idOt).with(user(operador)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.descripcion").value(TRABAJO));
    assertThat(eventos.stream(OrdenGenerada.class))
        .singleElement()
        .satisfies(e -> assertThat(e.tipo()).isEqualTo(TipoOT.PREVENTIVA))
        .satisfies(e -> assertThat(e.idIncidente()).isNull())
        .satisfies(e -> assertThat(e.idUsuario()).isEqualTo(jefatura.getId()));
    assertThat(bitacora(idOt))
        .singleElement()
        .satisfies(r -> assertThat(r).containsEntry("accion", "GENERACION"))
        .satisfies(r -> assertThat(r).containsEntry("tipo", "PREVENTIVA"))
        .satisfies(r -> assertThat(r).containsEntry("id_incidente", null));
  }

  @Test
  void lote_unaPorInstalacionSinRepetidasEnElOrdenPedido() throws Exception {
    programar(jefatura, List.of(segunda, primera, segunda), TRABAJO, hoy, null, null)
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$[*].instalacion.codigo", contains("TEST-PREV-2", "TEST-PREV-1")))
        .andExpect(jsonPath("$[*].estado", contains("PENDIENTE", "PENDIENTE")));

    assertThat(otsDe(primera)).hasSize(1);
    assertThat(otsDe(segunda)).hasSize(1);
    assertThat(eventos.stream(OrdenGenerada.class)).hasSize(2);
  }

  @Test
  void conCuadrillaYFecha_nacenAsignadasConSuTramo() throws Exception {
    programar(
            jefatura,
            List.of(primera, segunda),
            TRABAJO,
            hoy.plusDays(5),
            norte.getId(),
            hoy.plusDays(3))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$[*].estado", contains("ASIGNADA", "ASIGNADA")))
        .andExpect(jsonPath("$[0].cuadrilla.id").value(norte.getId()))
        .andExpect(jsonPath("$[0].fechaEjecucion").value(hoy.plusDays(3).toString()))
        .andExpect(jsonPath("$[0].fechaPrevista").value(hoy.plusDays(5).toString()));

    Long idOt = otsDe(primera).getFirst();
    assertThat(
            jdbc.queryForList(
                "SELECT id_cuadrilla FROM tramo_cuadrilla_ot"
                    + " WHERE id_orden_trabajo = ? AND hasta IS NULL",
                Long.class,
                idOt))
        .containsExactly(norte.getId());
    assertThat(eventos.stream(OrdenAsignada.class)).hasSize(2);
    assertThat(bitacora(idOt))
        .extracting(r -> r.get("accion"))
        .containsExactly("GENERACION", "CAMBIO_ESTADO", "ASIGNACION");
  }

  // --- Todo o nada ---

  @Test
  void instalacionInactivaOInexistente_400ConSusIdsYNoCreaNinguna() throws Exception {
    programar(jefatura, List.of(primera, inactiva, 999999L), TRABAJO, hoy, null, null)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.type").value("/errores/instalacion-invalida"))
        .andExpect(jsonPath("$.idsInstalacion", contains(inactiva.intValue(), 999999)));

    assertThat(otsDe(primera)).isEmpty();
    assertThat(eventos.stream(OrdenGenerada.class)).isEmpty();
  }

  @Test
  void fechaEjecucionAnteriorAHoy_400FechaAnteriorYNoCreaNinguna() throws Exception {
    programar(jefatura, List.of(primera), TRABAJO, hoy, norte.getId(), hoy.minusDays(1))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.type").value("/errores/fecha-anterior"));

    assertThat(otsDe(primera)).isEmpty();
    assertThat(eventos.stream(OrdenGenerada.class)).isEmpty(); // se valida antes de crear
  }

  @Test
  void cuadrillaInactiva_400ReglaNegocioSinCrearNiPublicar() throws Exception {
    jdbc.update("UPDATE cuadrilla SET activa = false WHERE id_cuadrilla = ?", norte.getId());

    programar(jefatura, List.of(primera), TRABAJO, hoy, norte.getId(), hoy)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.type").value("/errores/regla-negocio"));

    assertThat(otsDe(primera)).isEmpty();
    assertThat(eventos.stream(OrdenGenerada.class)).isEmpty();
  }

  @Test
  void descripcionAlLimiteConEspaciosEnLosExtremos_201() throws Exception {
    String alLimite = "a".repeat(2000);

    programar(jefatura, List.of(primera), "  " + alLimite + "  ", hoy, null, null)
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$[0].descripcion").value(alLimite));
  }

  // --- Datos del pedido ---

  @Test
  void fechaPrevistaAnteriorAHoy_400ReglaNegocio() throws Exception {
    programar(jefatura, List.of(primera), TRABAJO, hoy.minusDays(1), null, null)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.type").value("/errores/regla-negocio"));

    assertThat(otsDe(primera)).isEmpty();
  }

  @Test
  void cuadrillaSinFechaDeEjecucion_400ReglaNegocio() throws Exception {
    programar(jefatura, List.of(primera), TRABAJO, hoy, norte.getId(), null)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.type").value("/errores/regla-negocio"));

    assertThat(otsDe(primera)).isEmpty();
  }

  @Test
  void sinInstalacionesNiDescripcionNiFecha_400ValidacionConLosCampos() throws Exception {
    mvc.perform(
            post(PREVENTIVAS)
                .with(user(jefatura))
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"idsInstalacion": [], "descripcion": "  "}
                    """))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.type").value("/errores/validacion"))
        .andExpect(
            jsonPath(
                "$.errores[*].campo", hasItems("idsInstalacion", "descripcion", "fechaPrevista")));
  }

  // --- Permisos ---

  @Test
  void operadorTecnicoYEncargado_403YNoCreaNinguna() throws Exception {
    UsuarioAutenticado encargado =
        enSesion(
            guardarUsuario(
                "Encargado", "encargado.preventivas@ciemsa.com", Rol.ENCARGADO_STOCK, null));

    for (UsuarioAutenticado quien : List.of(operador, tecnico, encargado)) {
      programar(quien, List.of(primera), TRABAJO, hoy, null, null)
          .andExpect(status().isForbidden());
    }

    assertThat(otsDe(primera)).isEmpty();
  }

  @Test
  void sinSesion_401YNoCreaNinguna() throws Exception {
    mvc.perform(
            post(PREVENTIVAS).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{}"))
        .andExpect(status().isUnauthorized());

    assertThat(otsDe(primera)).isEmpty();
  }

  // --- Ayudas ---

  private ResultActions programar(
      UsuarioAutenticado quien,
      List<Long> idsInstalacion,
      String descripcion,
      LocalDate fechaPrevista,
      Long idCuadrilla,
      LocalDate fechaEjecucion)
      throws Exception {
    String ids = String.join(", ", idsInstalacion.stream().map(String::valueOf).toList());
    return mvc.perform(
        post(PREVENTIVAS)
            .with(user(quien))
            .with(csrf())
            .contentType(MediaType.APPLICATION_JSON)
            .content(
                """
                {"idsInstalacion": [%s], "descripcion": "%s", "fechaPrevista": "%s",
                 "idCuadrilla": %s, "fechaEjecucion": %s}
                """
                    .formatted(
                        ids,
                        descripcion,
                        fechaPrevista,
                        idCuadrilla,
                        fechaEjecucion == null ? "null" : "\"" + fechaEjecucion + "\"")));
  }

  /** Las OTs de la instalación, de la más vieja a la más nueva. */
  private List<Long> otsDe(Long idInstalacion) {
    return jdbc.queryForList(
        "SELECT id_orden_trabajo FROM orden_trabajo WHERE id_instalacion = ?"
            + " ORDER BY id_orden_trabajo",
        Long.class,
        idInstalacion);
  }

  /** La bitácora de la OT en orden, con el tipo y el incidente que guardó la generación. */
  private List<Map<String, Object>> bitacora(Long idOt) {
    return jdbc.queryForList(
        "SELECT accion, valor_nuevo->>'tipo' AS tipo, valor_nuevo->>'idIncidente' AS id_incidente"
            + " FROM registro_auditoria WHERE entidad = 'ORDEN_TRABAJO' AND id_entidad = ?"
            + " ORDER BY id_registro_auditoria",
        idOt);
  }

  private Long guardarInstalacion(String codigo) {
    Long id =
        instalacionRepository
            .save(
                Instalacion.crear(
                    codigo,
                    "Cruce " + codigo,
                    "Ruta 5",
                    new BigDecimal("-34.790000"),
                    new BigDecimal("-56.260000"),
                    mtop))
            .getId();
    instalaciones.add(id);
    return id;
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
