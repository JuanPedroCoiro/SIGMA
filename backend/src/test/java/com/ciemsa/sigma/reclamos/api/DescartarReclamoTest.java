package com.ciemsa.sigma.reclamos.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ciemsa.sigma.TestcontainersConfiguration;
import com.ciemsa.sigma.administracion.Usuario;
import com.ciemsa.sigma.administracion.UsuarioRepository;
import com.ciemsa.sigma.reclamos.domain.CanalReclamo;
import com.ciemsa.sigma.reclamos.domain.EstadoReclamo;
import com.ciemsa.sigma.reclamos.domain.Reclamo;
import com.ciemsa.sigma.reclamos.infrastructure.ReclamoRepository;
import com.ciemsa.sigma.shared.seguridad.Rol;
import com.ciemsa.sigma.shared.seguridad.UsuarioAutenticado;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

/** Descartar un reclamo (#187, CU-23 11a) contra PostgreSQL. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@Transactional
class DescartarReclamoTest {

  private static final Instant AHORA = Instant.parse("2026-12-19T13:00:00Z");

  @Autowired private WebApplicationContext context;
  @Autowired private ReclamoRepository reclamos;
  @Autowired private UsuarioRepository usuarios;
  @Autowired private JdbcTemplate jdbc;

  private MockMvc mvc;
  private UsuarioAutenticado operador;

  @BeforeEach
  void setUp() {
    mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    Usuario usuario =
        usuarios.save(
            Usuario.crear(
                "Operador", "operador.descartar@ciemsa.com", "$2a$10$hash", Rol.OPERADOR, null));
    operador = sesion(usuario.getId(), Rol.OPERADOR);
  }

  @Test
  void conMotivo_quedaDescartadoYEnLaBitacora() throws Exception {
    Reclamo reclamo = porRevisar("rec-descartar");

    descartar(
            operador, reclamo.getId(), "{\"motivo\": \"OTRO\", \"detalle\": \"  Es una prueba  \"}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.estado").value("DESCARTADO"));

    reclamos.flush();
    assertThat(reclamo.getDetalleDescarte()).isEqualTo("Es una prueba");
    assertThat(reclamo.getIdUsuarioDecision()).isEqualTo(operador.getId());
    assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM registro_auditoria"
                    + " WHERE entidad = 'RECLAMO' AND id_entidad = ? AND accion = 'DESCARTE'",
                Integer.class,
                reclamo.getId()))
        .isEqualTo(1);
  }

  @Test
  void otroSinDetalle_400YSiguePorRevisar() throws Exception {
    Reclamo reclamo = porRevisar("rec-sin-detalle");

    descartar(operador, reclamo.getId(), "{\"motivo\": \"OTRO\", \"detalle\": \"   \"}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.detail").value("Indicá el motivo del descarte."));

    assertThat(reclamo.getEstado()).isEqualTo(EstadoReclamo.POR_REVISAR);
  }

  @Test
  void sinMotivo_400Validacion() throws Exception {
    Reclamo reclamo = porRevisar("rec-sin-motivo");

    descartar(operador, reclamo.getId(), "{}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.type").value("/errores/validacion"));
  }

  @Test
  void dosVeces_400TransicionInvalida() throws Exception {
    Reclamo reclamo = porRevisar("rec-dos-veces");
    descartar(operador, reclamo.getId(), "{\"motivo\": \"BROMA\"}").andExpect(status().isOk());

    descartar(operador, reclamo.getId(), "{\"motivo\": \"BROMA\"}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.type").value("/errores/transicion-invalida"));
  }

  @Test
  void inexistente_404() throws Exception {
    descartar(operador, 999999L, "{\"motivo\": \"BROMA\"}").andExpect(status().isNotFound());
  }

  @Test
  void tecnico_403() throws Exception {
    Reclamo reclamo = porRevisar("rec-tecnico");

    descartar(sesion(1L, Rol.TECNICO), reclamo.getId(), "{\"motivo\": \"BROMA\"}")
        .andExpect(status().isForbidden());
  }

  // --- Ayudas ---

  private ResultActions descartar(UsuarioAutenticado quien, Long idReclamo, String cuerpo)
      throws Exception {
    return mvc.perform(
        post("/api/v1/reclamos/" + idReclamo + "/descartar")
            .with(user(quien))
            .with(csrf())
            .contentType(MediaType.APPLICATION_JSON)
            .content(cuerpo));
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
