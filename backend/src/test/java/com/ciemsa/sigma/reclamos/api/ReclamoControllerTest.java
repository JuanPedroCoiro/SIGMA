package com.ciemsa.sigma.reclamos.api;

import static org.hamcrest.Matchers.contains;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ciemsa.sigma.TestcontainersConfiguration;
import com.ciemsa.sigma.activos.Instalacion;
import com.ciemsa.sigma.activos.InstalacionRepository;
import com.ciemsa.sigma.ot.infrastructure.OrganismoRepository;
import com.ciemsa.sigma.reclamos.domain.AutorMensaje;
import com.ciemsa.sigma.reclamos.domain.CanalReclamo;
import com.ciemsa.sigma.reclamos.domain.FotoReclamo;
import com.ciemsa.sigma.reclamos.domain.MensajeReclamo;
import com.ciemsa.sigma.reclamos.domain.Reclamo;
import com.ciemsa.sigma.reclamos.domain.TipoMensaje;
import com.ciemsa.sigma.reclamos.infrastructure.FotoReclamoRepository;
import com.ciemsa.sigma.reclamos.infrastructure.MensajeReclamoRepository;
import com.ciemsa.sigma.reclamos.infrastructure.ReclamoRepository;
import com.ciemsa.sigma.shared.archivos.AlmacenArchivos;
import com.ciemsa.sigma.shared.archivos.TipoImagen;
import com.ciemsa.sigma.shared.seguridad.Rol;
import com.ciemsa.sigma.shared.seguridad.UsuarioAutenticado;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

/** Bandeja de reclamos (#186) contra PostgreSQL: permisos, orden, detalle y fotos ajenas. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@Transactional
class ReclamoControllerTest {

  private static final String RECLAMOS = "/api/v1/reclamos";
  private static final Instant AHORA = Instant.parse("2026-12-19T13:00:00Z");
  private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 1, 2, 3};

  @Autowired private WebApplicationContext context;
  @Autowired private ReclamoRepository reclamos;
  @Autowired private MensajeReclamoRepository mensajes;
  @Autowired private InstalacionRepository instalaciones;
  @Autowired private OrganismoRepository organismos;
  @Autowired private FotoReclamoRepository fotos;
  @Autowired private AlmacenArchivos almacenArchivos;

  private MockMvc mvc;
  private Long idInstalacion;

  @BeforeEach
  void setUp() {
    mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    idInstalacion =
        instalaciones
            .save(
                Instalacion.crear(
                    "TEST-REC-1",
                    "Cruce del reclamo",
                    "Ruta 1",
                    new BigDecimal("-34.900000"),
                    new BigDecimal("-56.160000"),
                    organismos.findByNombre("MTOP").orElseThrow().getId()))
            .getId();
  }

  @Test
  void listar_porRevisar_delMasViejoAlMasNuevoYSinLosEnConversacion() throws Exception {
    Reclamo nuevo = porRevisar("rec-nuevo", AHORA);
    Reclamo viejo = porRevisar("rec-viejo", AHORA.minusSeconds(3600));
    reclamos.save(Reclamo.iniciar(CanalReclamo.TELEGRAM, "rec-abierto", AHORA));

    mvc.perform(get(RECLAMOS).param("estado", "POR_REVISAR").with(user(en(Rol.OPERADOR))))
        .andExpect(status().isOk())
        .andExpect(
            jsonPath(
                "$.contenido[*].id", contains(viejo.getId().intValue(), nuevo.getId().intValue())))
        .andExpect(jsonPath("$.contenido[0].codigoInstalacion").value("TEST-REC-1"))
        .andExpect(jsonPath("$.contenido[0].cantidadFotos").value(0))
        .andExpect(jsonPath("$.totalElementos").value(2));
  }

  @Test
  void detalle_traeLaConversacionEnOrdenYNoElIdDelChat() throws Exception {
    Reclamo reclamo = porRevisar("rec-detalle", AHORA);
    mensajes.save(
        MensajeReclamo.nuevo(
            reclamo.getId(), AutorMensaje.PERSONA, TipoMensaje.TEXTO, "Hola", AHORA));
    mensajes.save(
        MensajeReclamo.nuevo(
            reclamo.getId(),
            AutorMensaje.SISTEMA,
            TipoMensaje.TEXTO,
            "¿Qué pasó?",
            AHORA.plusSeconds(1)));

    mvc.perform(get(RECLAMOS + "/" + reclamo.getId()).with(user(en(Rol.JEFATURA))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.estado").value("POR_REVISAR"))
        .andExpect(jsonPath("$.instalacion.nombre").value("Cruce del reclamo"))
        .andExpect(jsonPath("$.mensajes[*].autor", contains("PERSONA", "SISTEMA")))
        .andExpect(jsonPath("$.propuesta.categoria").doesNotExist())
        .andExpect(jsonPath("$.idChat").doesNotExist());
  }

  @Test
  void detalle_inexistente_404() throws Exception {
    mvc.perform(get(RECLAMOS + "/999999").with(user(en(Rol.OPERADOR))))
        .andExpect(status().isNotFound());
  }

  @Test
  void foto_delReclamo_devuelveLaImagenConCachePrivada() throws Exception {
    Reclamo reclamo = porRevisar("rec-foto", AHORA);
    FotoReclamo foto = conFoto(reclamo);

    mvc.perform(
            get(RECLAMOS + "/" + reclamo.getId() + "/fotos/" + foto.getId())
                .with(user(en(Rol.OPERADOR))))
        .andExpect(status().isOk())
        .andExpect(content().contentType("image/jpeg"))
        .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "max-age=3600, private"))
        .andExpect(content().bytes(JPEG));
  }

  @Test
  void foto_deOtroReclamo_404() throws Exception {
    Reclamo reclamo = porRevisar("rec-foto", AHORA);
    FotoReclamo ajena = conFoto(porRevisar("rec-otro", AHORA));

    mvc.perform(
            get(RECLAMOS + "/" + reclamo.getId() + "/fotos/" + ajena.getId())
                .with(user(en(Rol.OPERADOR))))
        .andExpect(status().isNotFound());
  }

  @ParameterizedTest
  @EnumSource(
      value = Rol.class,
      names = {"TECNICO", "ENCARGADO_STOCK"})
  void otrosRoles_403(Rol rol) throws Exception {
    mvc.perform(get(RECLAMOS).param("estado", "POR_REVISAR").with(user(en(rol))))
        .andExpect(status().isForbidden());
  }

  @Test
  void sinSesion_401() throws Exception {
    mvc.perform(get(RECLAMOS).param("estado", "POR_REVISAR")).andExpect(status().isUnauthorized());
  }

  // --- Ayudas ---

  /** Un reclamo que la persona confirmó en {@code confirmadoEn}. */
  private Reclamo porRevisar(String idChat, Instant confirmadoEn) {
    Reclamo reclamo = Reclamo.iniciar(CanalReclamo.TELEGRAM, idChat, confirmadoEn);
    ReflectionTestUtils.setField(reclamo, "descripcion", "La roja no prende");
    ReflectionTestUtils.setField(reclamo, "idInstalacion", idInstalacion);
    reclamo.confirmar(confirmadoEn);
    return reclamos.saveAndFlush(reclamo);
  }

  private FotoReclamo conFoto(Reclamo reclamo) {
    String ubicacion = almacenArchivos.guardar(JPEG, TipoImagen.JPEG.extension());
    return fotos.saveAndFlush(
        FotoReclamo.nueva(reclamo.getId(), TipoImagen.JPEG, JPEG.length, ubicacion));
  }

  /** Una sesión con ese rol: la bandeja no usa el usuario, solo el rol. */
  private static UsuarioAutenticado en(Rol rol) {
    return new UsuarioAutenticado(1L, "test@ciemsa.com", "Test", rol, null, true, null, null);
  }
}
