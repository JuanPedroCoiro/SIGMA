package com.ciemsa.sigma.reclamos.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.startsWith;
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
import com.ciemsa.sigma.administracion.Usuario;
import com.ciemsa.sigma.administracion.UsuarioRepository;
import com.ciemsa.sigma.ot.infrastructure.OrganismoRepository;
import com.ciemsa.sigma.reclamos.application.AvisoConversion;
import com.ciemsa.sigma.reclamos.domain.CanalReclamo;
import com.ciemsa.sigma.reclamos.domain.EstadoReclamo;
import com.ciemsa.sigma.reclamos.domain.FotoReclamo;
import com.ciemsa.sigma.reclamos.domain.Reclamo;
import com.ciemsa.sigma.reclamos.infrastructure.FotoReclamoRepository;
import com.ciemsa.sigma.reclamos.infrastructure.ReclamoRepository;
import com.ciemsa.sigma.shared.archivos.AlmacenArchivos;
import com.ciemsa.sigma.shared.archivos.TipoImagen;
import com.ciemsa.sigma.shared.seguridad.Rol;
import com.ciemsa.sigma.shared.seguridad.UsuarioAutenticado;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

/** Convertir un reclamo en incidente (#187, CU-23 pasos 11 y 12) contra PostgreSQL. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@Transactional
@RecordApplicationEvents
class ConvertirReclamoTest {

  private static final Instant AHORA = Instant.parse("2026-12-19T13:00:00Z");
  private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 1, 2, 3};

  @Autowired private WebApplicationContext context;
  @Autowired private ReclamoRepository reclamos;
  @Autowired private ApplicationEvents eventos;
  @Autowired private FotoReclamoRepository fotos;
  @Autowired private AlmacenArchivos almacenArchivos;
  @Autowired private UsuarioRepository usuarios;
  @Autowired private InstalacionRepository instalaciones;
  @Autowired private OrganismoRepository organismos;
  @Autowired private JdbcTemplate jdbc;

  private MockMvc mvc;
  private UsuarioAutenticado operador;
  private Long idInstalacion;
  private Long idCategoria;

  @BeforeEach
  void setUp() {
    mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    Usuario usuario =
        usuarios.save(
            Usuario.crear(
                "Operador", "operador.convertir@ciemsa.com", "$2a$10$hash", Rol.OPERADOR, null));
    operador = sesion(usuario.getId(), Rol.OPERADOR);
    idInstalacion =
        instalaciones
            .save(
                Instalacion.crear(
                    "TEST-CONV-1",
                    "Cruce a convertir",
                    "Ruta 1",
                    new BigDecimal("-34.900000"),
                    new BigDecimal("-56.160000"),
                    organismos.findByNombre("MTOP").orElseThrow().getId()))
            .getId();
    idCategoria =
        jdbc.queryForObject(
            "SELECT id_categoria_falla FROM categoria_falla WHERE nombre = 'Lámpara quemada'",
            Long.class);
  }

  @Test
  void porRevisar_creaElIncidenteConSuOtYQuedaConvertido() throws Exception {
    Reclamo reclamo = porRevisar("rec-convertir");

    convertir(operador, reclamo.getId(), idInstalacion)
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.numero", startsWith("INC-")))
        .andExpect(jsonPath("$.ordenTrabajo.numero", startsWith("OT-")));

    reclamos.flush();
    assertThat(reclamo.getEstado()).isEqualTo(EstadoReclamo.CONVERTIDO);
    assertThat(
            jdbc.queryForObject(
                "SELECT origen FROM incidente WHERE id_incidente = ?",
                String.class,
                reclamo.getIdIncidente()))
        .isEqualTo("MENSAJERIA");
    assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM registro_auditoria"
                    + " WHERE entidad = 'RECLAMO' AND id_entidad = ? AND accion = 'CONVERSION'",
                Integer.class,
                reclamo.getId()))
        .isEqualTo(1);
    assertThat(eventos.stream(AvisoConversion.class))
        .singleElement()
        .satisfies(
            aviso -> {
              assertThat(aviso.idChat()).isEqualTo("rec-convertir");
              assertThat(aviso.numeroReclamo()).startsWith("REC-");
              assertThat(aviso.numeroIncidente()).startsWith("INC-");
            });
  }

  @Test
  void convertido_elDetalleTraeElIncidente() throws Exception {
    Reclamo reclamo = porRevisar("rec-convertido-detalle");
    convertir(operador, reclamo.getId(), idInstalacion).andExpect(status().isCreated());

    mvc.perform(get("/api/v1/reclamos/" + reclamo.getId()).with(user(operador)))
        .andExpect(jsonPath("$.estado").value("CONVERTIDO"))
        .andExpect(jsonPath("$.incidente.numero", startsWith("INC-")));
  }

  @Test
  void conFoto_pasaUnaCopiaAlIncidente() throws Exception {
    Reclamo reclamo = porRevisar("rec-con-foto");
    String original = almacenArchivos.guardar(JPEG, TipoImagen.JPEG.extension());
    fotos.saveAndFlush(FotoReclamo.nueva(reclamo.getId(), TipoImagen.JPEG, JPEG.length, original));

    convertir(operador, reclamo.getId(), idInstalacion).andExpect(status().isCreated());

    String copia =
        jdbc.queryForObject(
            "SELECT ubicacion FROM adjunto WHERE id_incidente = ?",
            String.class,
            reclamo.getIdIncidente());
    assertThat(copia).isNotEqualTo(original);
    assertThat(almacenArchivos.leer(copia)).isEqualTo(JPEG);
  }

  @Test
  void dosVeces_400YNoCreaOtroIncidente() throws Exception {
    Reclamo reclamo = porRevisar("rec-convertir-dos");
    convertir(operador, reclamo.getId(), idInstalacion).andExpect(status().isCreated());

    convertir(operador, reclamo.getId(), idInstalacion)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.type").value("/errores/transicion-invalida"));

    assertThat(incidentesDeLaInstalacion()).isEqualTo(1);
  }

  @Test
  void instalacionInexistente_400YSiguePorRevisar() throws Exception {
    Reclamo reclamo = porRevisar("rec-sin-instalacion");

    convertir(operador, reclamo.getId(), 999999L)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.type").value("/errores/regla-negocio"));

    assertThat(reclamo.getEstado()).isEqualTo(EstadoReclamo.POR_REVISAR);
  }

  @Test
  void tecnico_403() throws Exception {
    Reclamo reclamo = porRevisar("rec-convertir-tecnico");

    convertir(sesion(1L, Rol.TECNICO), reclamo.getId(), idInstalacion)
        .andExpect(status().isForbidden());
  }

  // --- Ayudas ---

  private ResultActions convertir(UsuarioAutenticado quien, Long idReclamo, Long instalacion)
      throws Exception {
    return mvc.perform(
        post("/api/v1/reclamos/" + idReclamo + "/convertir")
            .with(user(quien))
            .with(csrf())
            .contentType(MediaType.APPLICATION_JSON)
            .content(
                """
          {"idInstalacion": %d, "idCategoriaFalla": %d, "descripcion": "La roja no prende"}
          """
                    .formatted(instalacion, idCategoria)));
  }

  private int incidentesDeLaInstalacion() {
    return jdbc.queryForObject(
        "SELECT count(*) FROM incidente WHERE id_instalacion = ?", Integer.class, idInstalacion);
  }

  private Reclamo porRevisar(String idChat) {
    Reclamo reclamo = Reclamo.iniciar(CanalReclamo.TELEGRAM, idChat, AHORA);
    ReflectionTestUtils.setField(reclamo, "descripcion", "La roja no prende");
    ReflectionTestUtils.setField(reclamo, "direccion", "Ruta 1 km 20");
    reclamo.confirmar(AHORA);
    return reclamos.saveAndFlush(reclamo);
  }

  private static UsuarioAutenticado sesion(Long id, Rol rol) {
    return new UsuarioAutenticado(id, "test@ciemsa.com", "Test", rol, null, true, null, null);
  }
}
