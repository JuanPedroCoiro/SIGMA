package com.ciemsa.sigma.reclamos.api;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ciemsa.sigma.TestcontainersConfiguration;
import com.ciemsa.sigma.reclamos.application.ProcesadorMensajes;
import com.ciemsa.sigma.shared.seguridad.Rol;
import com.ciemsa.sigma.shared.seguridad.UsuarioAutenticado;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * Canal simulado de punta a punta (#183): pedido, repetidos en la base, proceso asíncrono,
 * conversación (#184) y respuesta guardada en memoria. Sin {@code Thread.sleep}: se espera la cola.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
public class CanalSimuladoControllerTest {

  static final String SIMULADO = "/api/v1/canales/simulado";
  static final String MENSAJES = SIMULADO + "/mensajes";
  static final String BIENVENIDA = "asistente automático de CIEMSA";
  public static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0x10};

  @Autowired private WebApplicationContext context;
  @Autowired private ProcesadorMensajes procesador;

  private MockMvc mvc;
  private String chat;

  @BeforeEach
  void setUp() {
    mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    chat = "sim-" + UUID.randomUUID();
  }

  @Test
  void texto_empiezaLaConversacion() throws Exception {
    enviar("{\"idChat\":\"%s\",\"texto\":\"hola\"}".formatted(chat))
        .andExpect(status().isAccepted())
        .andExpect(jsonPath("$.repetido").value(false))
        .andExpect(jsonPath("$.idExterno").isNotEmpty());

    respuestas()
        .andExpect(status().isOk())
        .andExpect(jsonPath("$", hasSize(1)))
        .andExpect(jsonPath("$[0].tipo").value("PEDIDO_UBICACION"))
        .andExpect(jsonPath("$[0].texto").value(containsString(BIENVENIDA)));
  }

  @Test
  void ubicacion_contesta() throws Exception {
    enviar("{\"idChat\":\"%s\",\"latitud\":-34.9,\"longitud\":-56.16}".formatted(chat))
        .andExpect(status().isAccepted());

    respuestas().andExpect(jsonPath("$[0].texto").value(containsString(BIENVENIDA)));
  }

  @Test
  void boton_contesta() throws Exception {
    enviar("{\"idChat\":\"%s\",\"boton\":\"SI\"}".formatted(chat)).andExpect(status().isAccepted());

    respuestas().andExpect(jsonPath("$[0].texto").value(containsString("ya no está vigente")));
  }

  @Test
  void foto_contesta() throws Exception {
    mvc.perform(
            multipart(MENSAJES)
                .file(new MockMultipartFile("foto", "foto.jpg", "image/jpeg", JPEG))
                .param("idChat", chat)
                .param("leyenda", "la roja no prende")
                .with(user(en(Rol.OPERADOR)))
                .with(csrf()))
        .andExpect(status().isAccepted());

    respuestas().andExpect(jsonPath("$[0].texto").value(containsString(BIENVENIDA)));
  }

  @Test
  void foto_queNoEsImagen_400() throws Exception {
    byte[] pdf = "%PDF-1.7".getBytes(StandardCharsets.US_ASCII);

    mvc.perform(
            multipart(MENSAJES)
                .file(new MockMultipartFile("foto", "foto.jpg", "image/jpeg", pdf))
                .param("idChat", chat)
                .with(user(en(Rol.OPERADOR)))
                .with(csrf()))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.motivo").value("NO_ES_IMAGEN"));
  }

  @Test
  void mismoIdExterno_seProcesaUnaSolaVez() throws Exception {
    String cuerpo = "{\"idChat\":\"%s\",\"idExterno\":\"%s\",\"texto\":\"hola\"}";
    String id = UUID.randomUUID().toString();

    enviar(cuerpo.formatted(chat, id)).andExpect(jsonPath("$.repetido").value(false));
    enviar(cuerpo.formatted(chat, id))
        .andExpect(status().isAccepted())
        .andExpect(jsonPath("$.repetido").value(true));

    respuestas().andExpect(jsonPath("$", hasSize(1)));
  }

  @Test
  void variosContenidos_400() throws Exception {
    enviar("{\"idChat\":\"%s\",\"texto\":\"hola\",\"boton\":\"SI\"}".formatted(chat))
        .andExpect(status().isBadRequest());
  }

  @Test
  void sinContenido_400() throws Exception {
    enviar("{\"idChat\":\"%s\"}".formatted(chat)).andExpect(status().isBadRequest());
  }

  @Test
  void ubicacionFueraDeRango_400() throws Exception {
    enviar("{\"idChat\":\"%s\",\"latitud\":95,\"longitud\":0}".formatted(chat))
        .andExpect(status().isBadRequest());
  }

  @Test
  void borrarRespuestas_dejaElChatVacio() throws Exception {
    enviar("{\"idChat\":\"%s\",\"texto\":\"hola\"}".formatted(chat));
    respuestas().andExpect(jsonPath("$", hasSize(1)));

    mvc.perform(
            delete(SIMULADO + "/chats/" + chat + "/respuestas")
                .with(user(en(Rol.JEFATURA)))
                .with(csrf()))
        .andExpect(status().isNoContent());

    respuestas().andExpect(jsonPath("$", hasSize(0)));
  }

  @ParameterizedTest
  @EnumSource(
      value = Rol.class,
      names = {"TECNICO", "ENCARGADO_STOCK"})
  void otrosRoles_403AunConCuerpoInvalido(Rol rol) throws Exception {
    mvc.perform(
            post(MENSAJES)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}")
                .with(user(en(rol)))
                .with(csrf()))
        .andExpect(status().isForbidden());
    mvc.perform(get(SIMULADO + "/chats/" + chat + "/respuestas").with(user(en(rol))))
        .andExpect(status().isForbidden());
  }

  @Test
  void sinSesion_401() throws Exception {
    mvc.perform(
            post(MENSAJES)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"idChat\":\"x\",\"texto\":\"hola\"}")
                .with(csrf()))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void sinCsrf_403() throws Exception {
    mvc.perform(
            post(MENSAJES)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"idChat\":\"x\",\"texto\":\"hola\"}")
                .with(user(en(Rol.OPERADOR))))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.type").value("/errores/csrf"));
  }

  // --- Ayudas ---

  private ResultActions enviar(String json) throws Exception {
    return mvc.perform(
        post(MENSAJES)
            .contentType(MediaType.APPLICATION_JSON)
            .content(json)
            .with(user(en(Rol.OPERADOR)))
            .with(csrf()));
  }

  /** Las respuestas del chat, después de que se procesó todo lo encolado. */
  private ResultActions respuestas() throws Exception {
    procesador.esperarCola(Duration.ofSeconds(5));
    return mvc.perform(
        get(SIMULADO + "/chats/" + chat + "/respuestas").with(user(en(Rol.OPERADOR))));
  }

  static UsuarioAutenticado en(Rol rol) {
    return new UsuarioAutenticado(1L, "test@ciemsa.com", "Test", rol, null, true, null, null);
  }
}
