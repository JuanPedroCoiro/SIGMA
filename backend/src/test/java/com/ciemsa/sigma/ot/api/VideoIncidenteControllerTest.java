package com.ciemsa.sigma.ot.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ciemsa.sigma.TestcontainersConfiguration;
import com.ciemsa.sigma.activos.Instalacion;
import com.ciemsa.sigma.activos.InstalacionRepository;
import com.ciemsa.sigma.administracion.Cuadrilla;
import com.ciemsa.sigma.administracion.CuadrillaRepository;
import com.ciemsa.sigma.administracion.Usuario;
import com.ciemsa.sigma.administracion.UsuarioRepository;
import com.ciemsa.sigma.ot.application.VideoNuevo;
import com.ciemsa.sigma.ot.domain.Incidente;
import com.ciemsa.sigma.ot.domain.OrdenTrabajo;
import com.ciemsa.sigma.ot.domain.OrigenIncidente;
import com.ciemsa.sigma.ot.domain.Prioridad;
import com.ciemsa.sigma.ot.infrastructure.IncidenteRepository;
import com.ciemsa.sigma.ot.infrastructure.OrdenTrabajoRepository;
import com.ciemsa.sigma.ot.infrastructure.OrganismoRepository;
import com.ciemsa.sigma.shared.archivos.AlmacenArchivos;
import com.ciemsa.sigma.shared.seguridad.Rol;
import com.ciemsa.sigma.shared.seguridad.UsuarioAutenticado;
import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * El video del incidente (#119) contra PostgreSQL y el almacén en disco (carpeta temporal de los
 * tests). Los incidentes son de la instalación TEST-VIDEO-1.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class VideoIncidenteControllerTest {

  private static final String VIDEO = "/api/v1/incidentes/{id}/video";
  private static final String CONTENIDO = VIDEO + "/contenido";
  private static final String HASH = "$2a$10$hashDePrueba";

  /** Un MP4 de 64 bytes: la caja ftyp y después bytes distintos, para ver qué parte llega. */
  private static final byte[] MP4 = mp4(64);

  private static final byte[] JPEG = bytes(0xFF, 0xD8, 0xFF, 0xE0, 1, 2, 3, 4);

  @Autowired private WebApplicationContext context;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private AlmacenArchivos almacenArchivos;
  @Autowired private UsuarioRepository usuarioRepository;
  @Autowired private CuadrillaRepository cuadrillaRepository;
  @Autowired private InstalacionRepository instalacionRepository;
  @Autowired private OrganismoRepository organismoRepository;
  @Autowired private IncidenteRepository incidenteRepository;
  @Autowired private OrdenTrabajoRepository ordenTrabajoRepository;

  private MockMvc mvc;
  private final List<Long> usuarios = new ArrayList<>();
  private Long idCategoria;
  private Long idInstalacion;
  private Cuadrilla cuadrilla;
  private Cuadrilla otraCuadrilla;
  private UsuarioAutenticado operador;
  private UsuarioAutenticado tecnico;
  private UsuarioAutenticado tecnicoDeOtraCuadrilla;
  private Incidente incidente;

  @BeforeEach
  void setUp() {
    mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    cuadrilla = cuadrillaRepository.save(Cuadrilla.crear("Cuadrilla Video", null));
    otraCuadrilla = cuadrillaRepository.save(Cuadrilla.crear("Cuadrilla Video Sur", null));
    operador =
        enSesion(guardarUsuario("Operador", "operador.video@ciemsa.com", Rol.OPERADOR, null));
    tecnico =
        enSesion(guardarUsuario("Técnico", "tecnico.video@ciemsa.com", Rol.TECNICO, cuadrilla));
    tecnicoDeOtraCuadrilla =
        enSesion(
            guardarUsuario(
                "Técnico Sur", "tecnico.sur.video@ciemsa.com", Rol.TECNICO, otraCuadrilla));
    Long mtop = organismoRepository.findByNombre("MTOP").orElseThrow().getId();
    idCategoria =
        jdbc.queryForObject(
            "SELECT id_categoria_falla FROM categoria_falla WHERE nombre = 'Lámpara quemada'",
            Long.class);
    idInstalacion =
        instalacionRepository
            .save(
                Instalacion.crear(
                    "TEST-VIDEO-1",
                    "Cruce del video",
                    "Ruta 1",
                    new BigDecimal("-34.780000"),
                    new BigDecimal("-56.250000"),
                    mtop))
            .getId();
    incidente = registrarIncidente();
  }

  @AfterEach
  void tearDown() {
    String delTest =
        " WHERE id_incidente IN (SELECT id_incidente FROM incidente WHERE id_instalacion = ?)";
    jdbc.queryForList(
            "SELECT ubicacion FROM video_incidente" + delTest, String.class, idInstalacion)
        .forEach(almacenArchivos::borrar);
    jdbc.queryForList("SELECT ubicacion FROM adjunto" + delTest, String.class, idInstalacion)
        .forEach(almacenArchivos::borrar);
    jdbc.update("DELETE FROM video_incidente" + delTest, idInstalacion);
    jdbc.update("DELETE FROM adjunto" + delTest, idInstalacion);
    jdbc.update(
        "DELETE FROM tramo_cuadrilla_ot WHERE id_orden_trabajo IN"
            + " (SELECT id_orden_trabajo FROM orden_trabajo WHERE id_instalacion = ?)",
        idInstalacion);
    jdbc.update("DELETE FROM orden_trabajo WHERE id_instalacion = ?", idInstalacion);
    jdbc.update("DELETE FROM incidente WHERE id_instalacion = ?", idInstalacion);
    jdbc.update("DELETE FROM instalacion WHERE id_instalacion = ?", idInstalacion);
    usuarios.forEach(usuarioRepository::deleteById);
    cuadrillaRepository.deleteById(cuadrilla.getId());
    cuadrillaRepository.deleteById(otraCuadrilla.getId());
  }

  // --- Subir y ver ---

  @Test
  void operador_subeUnMp4_201YSeVenSusDatosYElContenido() throws Exception {
    subir(operador, incidente.getId(), video("semaforo.mp4", MP4))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.nombreOriginal").value("semaforo.mp4"))
        .andExpect(jsonPath("$.tipo").value("video/mp4"))
        .andExpect(jsonPath("$.tamanioBytes").value(MP4.length))
        .andExpect(
            jsonPath("$.url")
                .value("/api/v1/incidentes/" + incidente.getId() + "/video/contenido"));

    mvc.perform(get(VIDEO, incidente.getId()).with(user(operador)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.tipo").value("video/mp4"));
    mvc.perform(get(CONTENIDO, incidente.getId()).with(user(operador)))
        .andExpect(status().isOk())
        .andExpect(content().contentType("video/mp4"))
        .andExpect(content().bytes(MP4));
  }

  @Test
  void movYWebm_seReconocenPorElContenido() throws Exception {
    byte[] mov = mp4(32);
    System.arraycopy("qt  ".getBytes(StandardCharsets.US_ASCII), 0, mov, 8, 4);
    subir(operador, incidente.getId(), video("cruce.mp4", mov))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.tipo").value("video/quicktime"));

    Incidente otro = registrarIncidente();
    subir(operador, otro.getId(), video("cruce.mov", bytes(0x1A, 0x45, 0xDF, 0xA3, 1, 2)))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.tipo").value("video/webm"));
  }

  @Test
  void rangoDePrimerosDiezBytes_206ConContentRangeYEsaParte() throws Exception {
    subirElVideo();

    mvc.perform(
            get(CONTENIDO, incidente.getId())
                .header(HttpHeaders.RANGE, "bytes=0-9")
                .with(user(operador)))
        .andExpect(status().isPartialContent())
        .andExpect(header().string(HttpHeaders.CONTENT_RANGE, "bytes 0-9/" + MP4.length))
        .andExpect(content().contentType("video/mp4"))
        .andExpect(content().bytes(Arrays.copyOfRange(MP4, 0, 10)));
  }

  @Test
  void rangoDelMedio_206ConEsaParte() throws Exception {
    subirElVideo();

    mvc.perform(
            get(CONTENIDO, incidente.getId())
                .header(HttpHeaders.RANGE, "bytes=40-")
                .with(user(operador)))
        .andExpect(status().isPartialContent())
        .andExpect(header().string(HttpHeaders.CONTENT_RANGE, "bytes 40-63/" + MP4.length))
        .andExpect(content().bytes(Arrays.copyOfRange(MP4, 40, 64)));
  }

  @Test
  void subir_quedaEnLaBitacoraConQuienYQueVideo() throws Exception {
    String respuesta =
        subir(operador, incidente.getId(), video("semaforo.mp4", MP4))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    Integer idVideo = JsonPath.read(respuesta, "$.id");

    Map<String, Object> registro =
        jdbc.queryForMap(
            "SELECT id_usuario, valor_nuevo::text AS valor FROM registro_auditoria"
                + " WHERE entidad = 'INCIDENTE' AND id_entidad = ? AND accion = 'VIDEO_AGREGADO'",
            incidente.getId());
    assertThat(((Number) registro.get("id_usuario")).longValue()).isEqualTo(operador.getId());
    String valor = (String) registro.get("valor");
    assertThat((Integer) JsonPath.read(valor, "$.idVideo")).isEqualTo(idVideo);
    assertThat(valor).doesNotContain("semaforo.mp4");
  }

  @Test
  void elVideoNoApareceEntreLasFotos() throws Exception {
    subirElVideo();

    mvc.perform(get("/api/v1/incidentes/{id}/fotos", incidente.getId()).with(user(operador)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(0));
  }

  // --- Validaciones ---

  @Test
  void unaFotoConExtensionMp4_400VideoInvalidoYNoLoGuarda() throws Exception {
    subir(operador, incidente.getId(), video("trucho.mp4", JPEG))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.type").value("/errores/video-invalido"));
    sinVideo();
  }

  @Test
  void vacio_400VideoInvalido() throws Exception {
    subir(operador, incidente.getId(), video("vacio.mp4", new byte[0]))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.type").value("/errores/video-invalido"));
  }

  @Test
  void masDe50Mb_400VideoInvalido() throws Exception {
    subir(operador, incidente.getId(), video("largo.mp4", mp4((int) VideoNuevo.TAMANIO_MAXIMO + 1)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.type").value("/errores/video-invalido"))
        .andExpect(jsonPath("$.detail").value("«largo.mp4» supera los 50 MB."));
    sinVideo();
  }

  @Test
  void segundoVideo_409YQuedaElPrimero() throws Exception {
    subirElVideo();

    subir(operador, incidente.getId(), video("otro.mp4", mp4(16)))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.type").value("/errores/video-ya-cargado"));
    mvc.perform(get(CONTENIDO, incidente.getId()).with(user(operador)))
        .andExpect(content().bytes(MP4));
  }

  // --- Permisos y existencia ---

  @Test
  void tecnico_403AlSubir() throws Exception {
    asignarOt(cuadrilla);

    subir(tecnico, incidente.getId(), video("semaforo.mp4", MP4)).andExpect(status().isForbidden());
    sinVideo();
  }

  @Test
  void jefatura_subeDespuesDelRegistroConLaOtYaAsignada_201() throws Exception {
    UsuarioAutenticado jefatura =
        enSesion(guardarUsuario("Jefatura", "jefatura.video@ciemsa.com", Rol.JEFATURA, null));
    asignarOt(cuadrilla);

    subir(jefatura, incidente.getId(), video("despues.mp4", MP4)).andExpect(status().isCreated());
  }

  @Test
  void tecnicoDeLaCuadrillaDeLaOt_veElVideo() throws Exception {
    subirElVideo();
    asignarOt(cuadrilla);

    mvc.perform(get(VIDEO, incidente.getId()).with(user(tecnico))).andExpect(status().isOk());
    mvc.perform(get(CONTENIDO, incidente.getId()).with(user(tecnico)))
        .andExpect(status().isOk())
        .andExpect(content().bytes(MP4));
  }

  /**
   * La misma regla que las fotos del incidente (AccesoOt#verificarIncidente): desde #112, un
   * técnico ve cualquier OT en solo lectura, también el video del incidente.
   */
  @Test
  void tecnicoDeOtraCuadrilla_otAsignada_veElVideo() throws Exception {
    subirElVideo();
    asignarOt(cuadrilla);

    mvc.perform(get(VIDEO, incidente.getId()).with(user(tecnicoDeOtraCuadrilla)))
        .andExpect(status().isOk());
    mvc.perform(get(CONTENIDO, incidente.getId()).with(user(tecnicoDeOtraCuadrilla)))
        .andExpect(status().isOk())
        .andExpect(content().bytes(MP4));
  }

  @Test
  void sinVideo_404() throws Exception {
    mvc.perform(get(VIDEO, incidente.getId()).with(user(operador)))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.type").value("/errores/no-encontrado"));
    mvc.perform(get(CONTENIDO, incidente.getId()).with(user(operador)))
        .andExpect(status().isNotFound());
  }

  @Test
  void incidenteInexistente_404() throws Exception {
    subir(operador, 999999L, video("semaforo.mp4", MP4)).andExpect(status().isNotFound());
    mvc.perform(get(VIDEO, 999999L).with(user(tecnico))).andExpect(status().isNotFound());
  }

  // --- Ayudas ---

  private void subirElVideo() throws Exception {
    subir(operador, incidente.getId(), video("semaforo.mp4", MP4)).andExpect(status().isCreated());
  }

  private void sinVideo() {
    assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM video_incidente WHERE id_incidente = ?",
                Long.class,
                incidente.getId()))
        .isZero();
  }

  private ResultActions subir(UsuarioAutenticado quien, Long idIncidente, MockMultipartFile video)
      throws Exception {
    return mvc.perform(multipart(VIDEO, idIncidente).file(video).with(user(quien)).with(csrf()));
  }

  /** El tipo declarado es siempre video/mp4: lo que vale es el contenido. */
  private static MockMultipartFile video(String nombre, byte[] contenido) {
    return new MockMultipartFile("video", nombre, "video/mp4", contenido);
  }

  /** Un MP4 del tamaño pedido: la caja ftyp (marca isom) y después bytes que van cambiando. */
  private static byte[] mp4(int tamanio) {
    byte[] resultado = new byte[tamanio];
    for (int i = 12; i < tamanio; i++) {
      resultado[i] = (byte) i;
    }
    resultado[3] = 0x18;
    System.arraycopy("ftypisom".getBytes(StandardCharsets.US_ASCII), 0, resultado, 4, 8);
    return resultado;
  }

  private Incidente registrarIncidente() {
    return incidenteRepository.save(
        Incidente.registrar(
            idInstalacion,
            OrigenIncidente.MONITOREO,
            idCategoria,
            Prioridad.MEDIA,
            "Falla de prueba",
            operador.getId()));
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

  private static byte[] bytes(int... valores) {
    byte[] resultado = new byte[valores.length];
    for (int i = 0; i < valores.length; i++) {
      resultado[i] = (byte) valores[i];
    }
    return resultado;
  }

  /** Genera la OT del incidente (sin regla de SLA) y la asigna a la cuadrilla para hoy. */
  private void asignarOt(Cuadrilla aCuadrilla) {
    OrdenTrabajo ot = incidente.generarOrdenCorrectiva(Instant.now(), null);
    ot.asignar(aCuadrilla.getId(), LocalDate.now(), Instant.now());
    incidenteRepository.save(incidente);
    ordenTrabajoRepository.save(ot);
  }
}
