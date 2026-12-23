package com.ciemsa.sigma.reclamos.api;

import static com.ciemsa.sigma.reclamos.api.CanalSimuladoControllerTest.MENSAJES;
import static com.ciemsa.sigma.reclamos.api.CanalSimuladoControllerTest.en;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ciemsa.sigma.TestcontainersConfiguration;
import com.ciemsa.sigma.reclamos.application.ConversacionService;
import com.ciemsa.sigma.reclamos.application.ProcesadorMensajes;
import com.ciemsa.sigma.reclamos.domain.CanalNoDisponibleException;
import com.ciemsa.sigma.reclamos.domain.CanalReclamo;
import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje.BotonElegido;
import com.ciemsa.sigma.reclamos.domain.MensajeEntrante;
import com.ciemsa.sigma.reclamos.domain.Reclamo;
import com.ciemsa.sigma.reclamos.infrastructure.MensajeRecibidoRepository;
import com.ciemsa.sigma.reclamos.infrastructure.ReclamoRepository;
import com.ciemsa.sigma.reclamos.infrastructure.simulado.CanalSimulado;
import com.ciemsa.sigma.shared.seguridad.Rol;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * El proceso de los mensajes del simulado con espías (#183): la elección de un botón se confirma y
 * después llega a la conversación, también si la confirmación falla; un mensaje que falla no frena
 * al siguiente; y con la cola llena el pedido responde 503 sin dejar la marca.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@ExtendWith(OutputCaptureExtension.class)
class CanalSimuladoProcesoTest {

  private static final Duration ESPERA = Duration.ofSeconds(5);

  @Autowired private WebApplicationContext context;
  @Autowired private MensajeRecibidoRepository recibidos;
  @Autowired private ReclamoRepository reclamos;
  @MockitoSpyBean private ConversacionService conversacion;
  @MockitoSpyBean private CanalSimulado canal;
  @MockitoSpyBean private ProcesadorMensajes procesador;

  private MockMvc mvc;
  private String chat;

  @BeforeEach
  void setUp() {
    mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    chat = "sim-" + UUID.randomUUID();
  }

  @Test
  void boton_seConfirmaYDespuesLaEleccionLlegaALaConversacion() throws Exception {
    enviar("{\"idChat\":\"%s\",\"boton\":\"SI\"}".formatted(chat)).andExpect(status().isAccepted());
    procesador.esperarCola(ESPERA);

    InOrder orden = inOrder(canal, conversacion);
    orden.verify(canal).confirmarEleccion(new BotonElegido("SI", null));
    orden.verify(conversacion).recibir(argThat(m -> eleccion(m, "SI")), any());
    assertThat(canal.respuestas(chat)).hasSize(1);
  }

  @Test
  void boton_conConfirmacionQueFalla_laEleccionLlegaIgual(CapturedOutput salida) throws Exception {
    doThrow(new CanalNoDisponibleException(CanalReclamo.SIMULADO, "confirmarEleccion", 400))
        .when(canal)
        .confirmarEleccion(any());

    enviar("{\"idChat\":\"%s\",\"boton\":\"CORREGIR\"}".formatted(chat))
        .andExpect(status().isAccepted());
    procesador.esperarCola(ESPERA);

    verify(conversacion).recibir(argThat(m -> eleccion(m, "CORREGIR")), any());
    assertThat(canal.respuestas(chat)).hasSize(1);
    assertThat(salida.getOut()).contains("No se pudo confirmar la elección del mensaje");
  }

  @Test
  void fallaUnMensaje_elSiguienteSeProcesaIgual(CapturedOutput salida) throws Exception {
    doThrow(new IllegalStateException("falla de prueba"))
        .doCallRealMethod()
        .when(conversacion)
        .recibir(any(), any());

    enviar("{\"idChat\":\"%s\",\"texto\":\"texto que no va al log\"}".formatted(chat));
    enviar("{\"idChat\":\"%s\",\"texto\":\"segundo\"}".formatted(chat));
    procesador.esperarCola(ESPERA);

    assertThat(canal.respuestas(chat)).hasSize(1);
    assertThat(salida.getOut())
        .contains("Falló el proceso del mensaje")
        .doesNotContain("texto que no va al log")
        .doesNotContain(chat);
  }

  /**
   * Un error de la base no puede llevar al log el chat ni el texto (#184): ni SIGMA ni Hibernate.
   */
  @Test
  void fallaDeLaBase_elLogNoLlevaDatosDeLaPersona(CapturedOutput salida) throws Exception {
    String secreto = "texto privado " + UUID.randomUUID();
    doAnswer(
            invocacion -> {
              reclamos.saveAndFlush(
                  Reclamo.iniciar(
                      CanalReclamo.SIMULADO, chat, Instant.parse("2026-12-19T13:00:00Z")));
              return reclamos.saveAndFlush(
                  Reclamo.iniciar(
                      CanalReclamo.SIMULADO, chat, Instant.parse("2026-12-19T13:00:00Z")));
            })
        .doAnswer(
            invocacion -> {
              Reclamo invalido =
                  Reclamo.iniciar(
                      CanalReclamo.SIMULADO, chat + "-b", Instant.parse("2026-12-19T13:00:00Z"));
              invalido.indicarDescripcion(secreto);
              ReflectionTestUtils.setField(invalido, "turno", -1);
              return reclamos.saveAndFlush(invalido);
            })
        .doThrow(new IllegalStateException(secreto, new IllegalArgumentException(chat)))
        .when(conversacion)
        .recibir(any(), any());

    for (int i = 0; i < 3; i++) {
      enviar("{\"idChat\":\"%s\",\"texto\":\"%s\"}".formatted(chat, secreto));
    }
    procesador.esperarCola(ESPERA);

    assertThat(salida.getAll())
        .contains("uq_reclamo_conversacion_abierta")
        .contains("ck_reclamo_turno")
        .contains("(DataIntegrityViolationException)")
        .contains("(IllegalStateException)")
        .doesNotContain(secreto)
        .doesNotContain(chat);
  }

  @Test
  void colaLlena_503YSinMarca() throws Exception {
    String id = UUID.randomUUID().toString();
    doThrow(new TaskRejectedException("cola llena")).when(procesador).encolar(any());

    enviar("{\"idChat\":\"%s\",\"idExterno\":\"%s\",\"texto\":\"hola\"}".formatted(chat, id))
        .andExpect(status().isServiceUnavailable())
        .andExpect(jsonPath("$.type").value("/errores/canal-saturado"));

    assertThat(recibidos.existsByCanalAndIdExterno(CanalReclamo.SIMULADO, id)).isFalse();
    doCallRealMethod().when(procesador).encolar(any());
    enviar("{\"idChat\":\"%s\",\"idExterno\":\"%s\",\"texto\":\"hola\"}".formatted(chat, id))
        .andExpect(status().isAccepted())
        .andExpect(jsonPath("$.repetido").value(false));
  }

  private ResultActions enviar(String json) throws Exception {
    return mvc.perform(
        post(MENSAJES)
            .contentType(MediaType.APPLICATION_JSON)
            .content(json)
            .with(user(en(Rol.OPERADOR)))
            .with(csrf()));
  }

  private static boolean eleccion(MensajeEntrante mensaje, String valor) {
    return mensaje.contenido() instanceof BotonElegido boton && boton.valor().equals(valor);
  }
}
