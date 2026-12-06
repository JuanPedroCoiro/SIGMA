package com.ciemsa.sigma.administracion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ciemsa.sigma.TestcontainersConfiguration;
import com.ciemsa.sigma.activos.Instalacion;
import com.ciemsa.sigma.activos.InstalacionRepository;
import com.ciemsa.sigma.ot.domain.CierreTecnico;
import com.ciemsa.sigma.ot.domain.Incidente;
import com.ciemsa.sigma.ot.domain.MotivoPausa;
import com.ciemsa.sigma.ot.domain.OrdenTrabajo;
import com.ciemsa.sigma.ot.domain.OrigenIncidente;
import com.ciemsa.sigma.ot.domain.Prioridad;
import com.ciemsa.sigma.ot.infrastructure.IncidenteRepository;
import com.ciemsa.sigma.ot.infrastructure.OrdenTrabajoRepository;
import com.ciemsa.sigma.ot.infrastructure.OrganismoRepository;
import com.ciemsa.sigma.shared.seguridad.Rol;
import com.ciemsa.sigma.shared.seguridad.UsuarioAutenticado;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * Desactivar una cuadrilla con OTs (#161, CU-13) contra PostgreSQL: la rechazan las Asignadas, En
 * proceso y En pausa; las cerradas y validadas no. La cuadrilla no tiene técnicos.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class DesactivarCuadrillaTest {

  private static final String CUADRILLAS = "/api/v1/cuadrillas";
  private static final String HASH = "$2a$10$hashDePrueba";

  @Autowired private WebApplicationContext context;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private UsuarioRepository usuarioRepository;
  @Autowired private CuadrillaRepository cuadrillaRepository;
  @Autowired private InstalacionRepository instalacionRepository;
  @Autowired private OrganismoRepository organismoRepository;
  @Autowired private IncidenteRepository incidenteRepository;
  @Autowired private OrdenTrabajoRepository ordenTrabajoRepository;

  private MockMvc mvc;
  private final List<Long> usuarios = new ArrayList<>();
  private Instant ahora;
  private Long idCategoria;
  private Long idInstalacion;
  private Cuadrilla norte;
  private UsuarioAutenticado jefatura;

  @BeforeEach
  void setUp() {
    mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    ahora = Instant.now().truncatedTo(ChronoUnit.MICROS);
    norte = cuadrillaRepository.save(Cuadrilla.crear("Cuadrilla Baja Norte", null));
    jefatura = enSesion(guardarUsuario("Jefatura", "jefatura.baja@ciemsa.com", Rol.JEFATURA, null));
    Long mtop = organismoRepository.findByNombre("MTOP").orElseThrow().getId();
    idCategoria =
        jdbc.queryForObject(
            "SELECT id_categoria_falla FROM categoria_falla WHERE nombre = 'Lámpara quemada'",
            Long.class);
    idInstalacion =
        instalacionRepository
            .save(
                Instalacion.crear(
                    "TEST-BAJA-CUAD-1",
                    "Cruce de baja de cuadrilla",
                    "Ruta 1",
                    new BigDecimal("-34.790000"),
                    new BigDecimal("-56.260000"),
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

  @Test
  void conUnaOtAsignada_400ConLaCantidadYSigueActiva() throws Exception {
    guardarOt(ot -> ot.asignar(norte.getId(), LocalDate.now(), ahora));

    desactivar()
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.type").value("/errores/regla-negocio"))
        .andExpect(
            jsonPath("$.detail")
                .value(
                    "La cuadrilla Cuadrilla Baja Norte tiene 1 OT abierta."
                        + " Reasignala o liberala primero."));
    assertThat(activa()).isTrue();
  }

  @Test
  void conUnaOtEnPausa_400() throws Exception {
    guardarOt(
        ot -> {
          ot.asignar(norte.getId(), LocalDate.now(), ahora);
          ot.pausar(MotivoPausa.MATERIALES, null, jefatura.getId(), ahora);
        });

    desactivar()
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.type").value("/errores/regla-negocio"));
    assertThat(activa()).isTrue();
  }

  @Test
  void soloConOtsCerradasOValidadas_204EInactiva() throws Exception {
    guardarOt(this::cerrar);
    guardarOt(
        ot -> {
          cerrar(ot);
          ot.validar("Sin enlace", ahora);
        });

    desactivar().andExpect(status().isNoContent());
    assertThat(activa()).isFalse();
  }

  // --- Ayudas ---

  private ResultActions desactivar() throws Exception {
    return mvc.perform(
        post(CUADRILLAS + "/" + norte.getId() + "/desactivar").with(user(jefatura)).with(csrf()));
  }

  private boolean activa() {
    return cuadrillaRepository.findById(norte.getId()).orElseThrow().isActiva();
  }

  private void cerrar(OrdenTrabajo ot) {
    ot.asignar(norte.getId(), LocalDate.now(), ahora);
    ot.iniciar(ahora);
    ot.cerrarTecnicamente(
        new CierreTecnico("Lámpara quemada", "Cambio de lámpara", null), UUID.randomUUID(), ahora);
  }

  /** Una OT correctiva sin SLA en la instalación del test, con el ajuste aplicado. */
  private void guardarOt(Consumer<OrdenTrabajo> ajuste) {
    Incidente incidente =
        incidenteRepository.save(
            Incidente.registrar(
                idInstalacion,
                OrigenIncidente.MONITOREO,
                idCategoria,
                Prioridad.MEDIA,
                "Falla de prueba",
                jefatura.getId()));
    OrdenTrabajo ot = incidente.generarOrdenCorrectiva(ahora, null);
    ajuste.accept(ot);
    incidenteRepository.save(incidente);
    ordenTrabajoRepository.save(ot);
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
