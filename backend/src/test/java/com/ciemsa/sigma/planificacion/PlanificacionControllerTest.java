package com.ciemsa.sigma.planificacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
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
import com.ciemsa.sigma.shared.seguridad.Rol;
import com.ciemsa.sigma.shared.seguridad.UsuarioAutenticado;
import jakarta.persistence.EntityManagerFactory;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * Planificación semanal por cuadrilla (#136, HU-06) contra PostgreSQL. La base también tiene los
 * datos ficticios de db/datos-prueba y lo que dejan otros tests: las aserciones filtran por las
 * cuadrillas y las instalaciones de este test. La semana es una lejana en el futuro, para que la
 * asignación de CU-2 (que rechaza fechas pasadas) se pueda usar en cualquier día. Las estadísticas
 * de Hibernate cuentan las consultas (criterio «sin N+1»).
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
class PlanificacionControllerTest {

  private static final String PLANIFICACION = "/api/v1/planificacion";
  private static final String HASH = "$2a$10$hashDePrueba";

  @Autowired private WebApplicationContext context;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private EntityManagerFactory entityManagerFactory;
  @Autowired private UsuarioRepository usuarioRepository;
  @Autowired private CuadrillaRepository cuadrillaRepository;
  @Autowired private InstalacionRepository instalacionRepository;
  @Autowired private OrganismoRepository organismoRepository;
  @Autowired private IncidenteRepository incidenteRepository;
  @Autowired private OrdenTrabajoRepository ordenTrabajoRepository;
  @Autowired private Clock clock;
  @Autowired private ZoneId zonaHoraria;

  private MockMvc mvc;
  private final List<Long> usuarios = new ArrayList<>();
  private final List<Long> cuadrillas = new ArrayList<>();
  private Instant ahora;
  private LocalDate hoy;
  private LocalDate lunes;
  private Long mtop;
  private Long idCategoria;
  private Long idInstalacion;
  private Cuadrilla norte;
  private Cuadrilla sur;
  private UsuarioAutenticado jefatura;
  private UsuarioAutenticado operador;
  private UsuarioAutenticado tecnico;
  private UsuarioAutenticado encargadoStock;

  @BeforeEach
  void setUp() {
    mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    ahora = Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
    // El mismo «hoy» que calcula el servicio (Clock y zona de TiempoConfig).
    hoy = LocalDate.ofInstant(ahora, zonaHoraria);
    lunes = hoy.plusWeeks(10).with(DayOfWeek.MONDAY);
    norte = guardarCuadrilla("Cuadrilla Planificación Norte");
    sur = guardarCuadrilla("Cuadrilla Planificación Sur");
    jefatura =
        enSesion(guardarUsuario("Jefatura", "jefatura.planif@ciemsa.com", Rol.JEFATURA, null));
    operador =
        enSesion(guardarUsuario("Operador", "operador.planif@ciemsa.com", Rol.OPERADOR, null));
    tecnico = enSesion(guardarUsuario("Técnico", "tecnico.planif@ciemsa.com", Rol.TECNICO, norte));
    encargadoStock =
        enSesion(guardarUsuario("Encargado", "stock.planif@ciemsa.com", Rol.ENCARGADO_STOCK, null));
    mtop = organismoRepository.findByNombre("MTOP").orElseThrow().getId();
    idCategoria =
        jdbc.queryForObject(
            "SELECT id_categoria_falla FROM categoria_falla WHERE nombre = 'Lámpara quemada'",
            Long.class);
    idInstalacion =
        instalacionRepository
            .save(
                Instalacion.crear(
                    "TEST-PLANIF-1",
                    "Cruce de planificación",
                    "Ruta 8",
                    new BigDecimal("-34.800000"),
                    new BigDecimal("-56.270000"),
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
    jdbc.update(
        "DELETE FROM reprogramacion WHERE id_orden_trabajo IN" + ordenesDeLaInstalacion,
        idInstalacion);
    jdbc.update("DELETE FROM orden_trabajo WHERE id_instalacion = ?", idInstalacion);
    jdbc.update("DELETE FROM incidente WHERE id_instalacion = ?", idInstalacion);
    jdbc.update("DELETE FROM instalacion WHERE id_instalacion = ?", idInstalacion);
    usuarios.forEach(usuarioRepository::deleteById);
    cuadrillas.forEach(cuadrillaRepository::deleteById);
  }

  // --- La semana ---

  @Test
  void semana_lasOtsAsignadasPorCuadrillaYDia() throws Exception {
    OrdenTrabajo correctiva = guardarCorrectiva(o -> o.asignar(norte.getId(), lunes, ahora));
    OrdenTrabajo preventiva =
        guardarPreventiva(lunes, o -> o.asignar(norte.getId(), lunes.plusDays(2), ahora));
    OrdenTrabajo deSur = guardarCorrectiva(o -> o.asignar(sur.getId(), lunes.plusDays(6), ahora));

    semana(jefatura, lunes)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.desde").value(lunes.toString()))
        .andExpect(jsonPath("$.hasta").value(lunes.plusDays(6).toString()))
        .andExpect(jsonPath(dias(norte) + ".fecha", contains(semanaDe(lunes))))
        .andExpect(jsonPath(ordenesDelDia(norte, 0) + ".numero", contains(correctiva.getNumero())))
        .andExpect(jsonPath(ordenesDelDia(norte, 0) + ".tipo", contains("CORRECTIVA")))
        .andExpect(jsonPath(ordenesDelDia(norte, 0) + ".prioridad", contains("MEDIA")))
        .andExpect(jsonPath(ordenesDelDia(norte, 1), empty()))
        .andExpect(jsonPath(ordenesDelDia(norte, 2) + ".numero", contains(preventiva.getNumero())))
        .andExpect(jsonPath(ordenesDelDia(norte, 2) + ".tipo", contains("PREVENTIVA")))
        .andExpect(jsonPath(ordenesDelDia(norte, 2) + ".fechaPrevista", contains(lunes.toString())))
        .andExpect(
            jsonPath(ordenesDelDia(norte, 2) + ".instalacion.codigo", contains("TEST-PLANIF-1")))
        .andExpect(jsonPath(ordenesDelDia(sur, 6) + ".numero", contains(deSur.getNumero())))
        .andExpect(jsonPath(dias(sur) + ".fecha", contains(semanaDe(lunes))));
  }

  @Test
  void desdeQueNoEsLunes_devuelveLaSemanaDeEseDia() throws Exception {
    semana(jefatura, lunes.plusDays(2))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.desde").value(lunes.toString()))
        .andExpect(jsonPath("$.hasta").value(lunes.plusDays(6).toString()));
  }

  @Test
  void fueraDeLaSemanaOTerminadas_noAparecen() throws Exception {
    guardarCorrectiva(o -> o.asignar(norte.getId(), lunes.plusDays(7), ahora)); // semana siguiente
    // Anterior a la semana pero posterior a hoy: tampoco es atrasada.
    guardarCorrectiva(o -> o.asignar(norte.getId(), lunes.minusDays(1), ahora));
    guardarCorrectiva(
        o -> {
          o.asignar(norte.getId(), lunes, ahora);
          o.iniciar(ahora);
          o.cerrarTecnicamente(
              new CierreTecnico("Lámpara quemada", "Cambio de lámpara", null),
              UUID.randomUUID(),
              ahora);
        });

    semana(jefatura, lunes)
        .andExpect(status().isOk())
        .andExpect(jsonPath(dias(norte) + ".ordenes[*]", empty()))
        .andExpect(jsonPath(atrasadas(norte), contains(empty())));
  }

  // --- Atrasadas (#161) ---

  @Test
  void atrasadas_aparecenEnSuCuadrillaPorFechaYNoEnLosDias() throws Exception {
    OrdenTrabajo ayer =
        guardarCorrectiva(
            o -> {
              o.asignar(norte.getId(), hoy.minusDays(1), ahora);
              o.pausar(MotivoPausa.CLIMA, null, jefatura.getId(), ahora);
            });
    OrdenTrabajo haceTres =
        guardarCorrectiva(o -> o.asignar(norte.getId(), hoy.minusDays(3), ahora));

    semana(jefatura, lunes)
        .andExpect(status().isOk())
        .andExpect(
            jsonPath(
                atrasadas(norte) + "[*].numero", contains(haceTres.getNumero(), ayer.getNumero())))
        .andExpect(
            jsonPath(
                atrasadas(norte) + "[*].fechaEjecucion",
                contains(hoy.minusDays(3).toString(), hoy.minusDays(1).toString())))
        .andExpect(jsonPath(atrasadas(norte) + "[*].estado", contains("ASIGNADA", "EN_PAUSA")))
        .andExpect(jsonPath(dias(norte) + ".ordenes[*]", empty()))
        .andExpect(jsonPath(atrasadas(sur), contains(empty())));
  }

  @Test
  void semanaFutura_otDeManana_noApareceNiEnAtrasadasNiEnLosDias() throws Exception {
    guardarCorrectiva(o -> o.asignar(norte.getId(), hoy.plusDays(1), ahora));

    semana(jefatura, lunes)
        .andExpect(status().isOk())
        .andExpect(jsonPath(atrasadas(norte), contains(empty())))
        .andExpect(jsonPath(dias(norte) + ".ordenes[*]", empty()));
  }

  @Test
  void semanaPasada_atrasadasVacia() throws Exception {
    LocalDate lunesPasado = hoy.minusWeeks(2).with(DayOfWeek.MONDAY);
    guardarCorrectiva(o -> o.asignar(norte.getId(), lunesPasado.minusDays(3), ahora));

    semana(jefatura, lunesPasado)
        .andExpect(status().isOk())
        .andExpect(jsonPath(atrasadas(norte), contains(empty())));
  }

  @Test
  void cerradaConFechaVieja_noApareceEnAtrasadas() throws Exception {
    guardarCorrectiva(
        o -> {
          o.asignar(norte.getId(), hoy.minusDays(2), ahora);
          o.iniciar(ahora);
          o.cerrarTecnicamente(
              new CierreTecnico("Lámpara quemada", "Cambio de lámpara", null),
              UUID.randomUUID(),
              ahora);
        });

    semana(jefatura, lunes)
        .andExpect(status().isOk())
        .andExpect(jsonPath(atrasadas(norte), contains(empty())));
  }

  @Test
  void pendientesSinAsignar_correctivasPorVencimientoYPreventivasPorFechaPrevista()
      throws Exception {
    OrdenTrabajo masTarde = guardarPreventiva(lunes.plusDays(4), o -> {});
    OrdenTrabajo antes = guardarPreventiva(lunes.plusDays(1), o -> {});
    OrdenTrabajo conSla = guardarCorrectivaConSla(Duration.ofHours(8), o -> {});
    guardarPreventiva(lunes, o -> o.pausar(MotivoPausa.CLIMA, null, jefatura.getId(), ahora));
    guardarPreventiva(lunes, o -> o.asignar(norte.getId(), lunes, ahora)); // ya asignada

    semana(jefatura, lunes)
        .andExpect(status().isOk())
        .andExpect(
            jsonPath(
                "$.pendientesSinAsignar[?(@.instalacion.id == %d)].numero".formatted(idInstalacion),
                contains(conSla.getNumero(), antes.getNumero(), masTarde.getNumero())))
        .andExpect(
            jsonPath(
                "$.pendientesSinAsignar[?(@.instalacion.id == %d)].estado".formatted(idInstalacion),
                contains("PENDIENTE", "PENDIENTE", "PENDIENTE")));
  }

  @Test
  void cuadrillaInactiva_noApareceYLasActivasTraenSusTecnicos() throws Exception {
    Cuadrilla inactiva = guardarCuadrilla("Cuadrilla Planificación Inactiva");
    inactiva.desactivar(0, 0);
    cuadrillaRepository.save(inactiva);

    semana(jefatura, lunes)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.cuadrillas[?(@.id == %d)]".formatted(inactiva.getId()), empty()))
        .andExpect(jsonPath(cuadrilla(norte) + ".tecnicosActivos", contains(1)))
        .andExpect(jsonPath(cuadrilla(sur) + ".tecnicosActivos", contains(0)));
  }

  @Test
  void vencida_seMarcaEnLaPlanificacion() throws Exception {
    OrdenTrabajo vencida =
        guardarCorrectivaConSla(Duration.ofHours(-1), o -> o.asignar(norte.getId(), lunes, ahora));
    OrdenTrabajo enPlazo =
        guardarCorrectivaConSla(Duration.ofHours(8), o -> o.asignar(norte.getId(), lunes, ahora));

    semana(jefatura, lunes)
        .andExpect(status().isOk())
        .andExpect(jsonPath(orden(norte, 0, vencida) + ".vencida", contains(true)))
        .andExpect(jsonPath(orden(norte, 0, enPlazo) + ".vencida", contains(false)))
        .andExpect(jsonPath(orden(norte, 0, enPlazo) + ".slaDefinido", contains(true)));
  }

  // --- Mover (CU-2) ---

  @Test
  void moverDeDia_conLaAsignacionDeCU2_laPlanificacionLoRefleja() throws Exception {
    OrdenTrabajo ot = guardarCorrectiva(o -> o.asignar(norte.getId(), lunes, ahora));

    mvc.perform(
            post("/api/v1/ordenes/asignar")
                .with(user(jefatura))
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"idsOrdenTrabajo": [%d], "idCuadrilla": %d, "fechaEjecucion": "%s",
                     "motivo": "CLIMA"}
                    """
                        .formatted(ot.getId(), sur.getId(), lunes.plusDays(3))))
        .andExpect(status().isOk());

    semana(jefatura, lunes)
        .andExpect(status().isOk())
        .andExpect(jsonPath(ordenesDelDia(norte, 0), empty()))
        .andExpect(jsonPath(ordenesDelDia(sur, 3) + ".numero", contains(ot.getNumero())));
  }

  // --- Sin N+1 ---

  @Test
  void tresConsultas_sinImportarCuantasCuadrillasYOts() throws Exception {
    guardarCorrectiva(o -> o.asignar(norte.getId(), lunes, ahora));
    long conPocas = consultasDe(() -> semana(jefatura, lunes).andExpect(status().isOk()));

    for (int i = 0; i < 3; i++) {
      Cuadrilla otra = guardarCuadrilla("Cuadrilla Planificación Extra " + i);
      guardarCorrectiva(o -> o.asignar(otra.getId(), lunes.plusDays(1), ahora));
      guardarCorrectiva(o -> o.asignar(otra.getId(), hoy.minusDays(1), ahora)); // atrasada
      guardarPreventiva(lunes, o -> o.asignar(sur.getId(), lunes.plusDays(2), ahora));
      guardarPreventiva(lunes, o -> {});
    }
    long conMuchas = consultasDe(() -> semana(jefatura, lunes).andExpect(status().isOk()));

    assertThat(conPocas).isEqualTo(3);
    assertThat(conMuchas).isEqualTo(conPocas);
  }

  // --- Datos del pedido y permisos ---

  @Test
  void sinDesde_400Validacion() throws Exception {
    mvc.perform(get(PLANIFICACION).with(user(jefatura)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.type").value("/errores/validacion"));
  }

  @Test
  void sinSesion_401() throws Exception {
    mvc.perform(get(PLANIFICACION).param("desde", lunes.toString()))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void operadorTecnicoYEncargadoDeStock_403() throws Exception {
    for (UsuarioAutenticado quien : List.of(operador, tecnico, encargadoStock)) {
      semana(quien, lunes).andExpect(status().isForbidden());
    }
  }

  // --- Ayudas ---

  private ResultActions semana(UsuarioAutenticado quien, LocalDate desde) throws Exception {
    return mvc.perform(get(PLANIFICACION).param("desde", desde.toString()).with(user(quien)));
  }

  /** Cuántas consultas preparó Hibernate durante la llamada. */
  private long consultasDe(Llamada llamada) throws Exception {
    Statistics estadisticas = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
    estadisticas.clear();
    llamada.hacer();
    return estadisticas.getPrepareStatementCount();
  }

  @FunctionalInterface
  private interface Llamada {
    void hacer() throws Exception;
  }

  private static String cuadrilla(Cuadrilla c) {
    return "$.cuadrillas[?(@.id == %d)]".formatted(c.getId());
  }

  /** La lista de atrasadas de la cuadrilla (envuelta en otra lista por el filtro). */
  private static String atrasadas(Cuadrilla c) {
    return cuadrilla(c) + ".atrasadas";
  }

  private static String dias(Cuadrilla c) {
    return cuadrilla(c) + ".dias[*]";
  }

  /** Las OTs del día {@code n} (0 = lunes) de la cuadrilla. */
  private static String ordenesDelDia(Cuadrilla c, int n) {
    return cuadrilla(c) + ".dias[%d].ordenes[*]".formatted(n);
  }

  /** Una OT en el día {@code n} de la cuadrilla. */
  private static String orden(Cuadrilla c, int n, OrdenTrabajo ot) {
    return cuadrilla(c) + ".dias[%d].ordenes[?(@.id == %d)]".formatted(n, ot.getId());
  }

  private static String[] semanaDe(LocalDate lunes) {
    return lunes.datesUntil(lunes.plusDays(7)).map(LocalDate::toString).toArray(String[]::new);
  }

  /** Correctiva MEDIA sin SLA en la instalación del test, con el ajuste aplicado. */
  private OrdenTrabajo guardarCorrectiva(Consumer<OrdenTrabajo> ajuste) {
    return guardarCorrectiva(ahora, null, ajuste);
  }

  /**
   * Correctiva MEDIA con una regla de {@code plazo} horas contadas desde hace un día: con plazo
   * negativo ya está vencida.
   */
  private OrdenTrabajo guardarCorrectivaConSla(Duration plazo, Consumer<OrdenTrabajo> ajuste) {
    Instant inicio = ahora.minus(Duration.ofDays(1));
    long horas = Duration.ofDays(1).plus(plazo).toHours();
    ReglaSLA regla = ReglaSLA.crear(mtop, Prioridad.MEDIA, 1, (int) horas);
    return guardarCorrectiva(inicio, regla, ajuste);
  }

  private OrdenTrabajo guardarCorrectiva(
      Instant inicioSla, ReglaSLA regla, Consumer<OrdenTrabajo> ajuste) {
    Incidente incidente =
        incidenteRepository.save(
            Incidente.registrar(
                idInstalacion,
                OrigenIncidente.MONITOREO,
                idCategoria,
                Prioridad.MEDIA,
                "Falla de prueba",
                operador.getId()));
    OrdenTrabajo ot = incidente.generarOrdenCorrectiva(inicioSla, regla);
    ajuste.accept(ot);
    incidenteRepository.save(incidente);
    return ordenTrabajoRepository.save(ot);
  }

  private OrdenTrabajo guardarPreventiva(LocalDate fechaPrevista, Consumer<OrdenTrabajo> ajuste) {
    OrdenTrabajo ot =
        OrdenTrabajo.preventiva(idInstalacion, "Mantenimiento preventivo", fechaPrevista, ahora);
    ajuste.accept(ot);
    return ordenTrabajoRepository.save(ot);
  }

  private Cuadrilla guardarCuadrilla(String nombre) {
    Cuadrilla cuadrilla = cuadrillaRepository.save(Cuadrilla.crear(nombre, null));
    cuadrillas.add(cuadrilla.getId());
    return cuadrilla;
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
