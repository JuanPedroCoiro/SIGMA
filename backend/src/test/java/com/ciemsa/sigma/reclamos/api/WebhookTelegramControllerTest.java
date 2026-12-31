package com.ciemsa.sigma.reclamos.api;

import static com.ciemsa.sigma.reclamos.infrastructure.telegram.UpdatesDePrueba.conIdNuevo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ciemsa.sigma.TestcontainersConfiguration;
import com.ciemsa.sigma.reclamos.application.ConversacionService;
import com.ciemsa.sigma.reclamos.application.ProcesadorMensajes;
import com.ciemsa.sigma.reclamos.domain.CanalNoDisponibleException;
import com.ciemsa.sigma.reclamos.domain.CanalReclamo;
import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje.BotonElegido;
import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje.Texto;
import com.ciemsa.sigma.reclamos.domain.MensajeEntrante;
import com.ciemsa.sigma.reclamos.infrastructure.MensajeRecibidoRepository;
import com.ciemsa.sigma.reclamos.infrastructure.telegram.ClienteTelegram;
import com.ciemsa.sigma.reclamos.infrastructure.telegram.VerificadorSecretoTelegram;
import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * Webhook de Telegram con Telegram prendido, contra PostgreSQL (#183): secreto, repetidos, cuerpos
 * que no se entienden, botones y logs sin datos personales ni el token. La API de Telegram apunta a
 * un puerto cerrado: si un test no reemplaza la llamada, falla enseguida como fallaría la red.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(
    properties = {
      "sigma.canales.telegram.habilitado=true",
      "sigma.canales.telegram.token=" + WebhookTelegramControllerTest.TOKEN,
      "sigma.canales.telegram.secreto=" + WebhookTelegramControllerTest.SECRETO,
      "sigma.canales.telegram.timeout-conexion=1s",
      "sigma.canales.telegram.timeout-lectura=1s"
    })
@ExtendWith(OutputCaptureExtension.class)
class WebhookTelegramControllerTest {

  static final String TOKEN = "987654321:AAF-token_ficticio_del_webhook";
  static final String SECRETO = "secreto-del-webhook_1";
  private static final String RUTA = WebhookTelegramController.RUTA;
  private static final String HEADER = VerificadorSecretoTelegram.HEADER;
  private static final String CHAT = "4242001";
  private static final Duration ESPERA = Duration.ofSeconds(10);
  private static final Pattern UPDATE_ID = Pattern.compile("\"update_id\": (\\d+)");

  /** Un puerto que se abre y se cierra: nadie escucha ahí y la conexión se rechaza al instante. */
  @DynamicPropertySource
  static void apiDeTelegramCerrada(DynamicPropertyRegistry registro) throws IOException {
    int puerto;
    try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
      puerto = socket.getLocalPort();
    }
    registro.add("sigma.canales.telegram.url-api", () -> "http://127.0.0.1:" + puerto);
  }

  @Autowired private WebApplicationContext context;
  @Autowired private ProcesadorMensajes procesador;
  @Autowired private MensajeRecibidoRepository recibidos;
  @MockitoSpyBean private ConversacionService conversacion;
  @MockitoSpyBean private ClienteTelegram cliente;

  private MockMvc mvc;

  @BeforeEach
  void setUp() {
    mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
  }

  // --- Secreto ---

  @Test
  void sinHeader_401YNoProcesaNada() throws Exception {
    String update = conIdNuevo("texto");

    mvc.perform(post(RUTA).contentType(MediaType.APPLICATION_JSON).content(update))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.type").value("/errores/secreto-webhook"));

    procesador.esperarCola(ESPERA);
    verify(conversacion, never()).recibir(any(), any());
    assertThat(recibidos.existsByCanalAndIdExterno(CanalReclamo.TELEGRAM, idDe(update))).isFalse();
  }

  @Test
  void headerIncorrecto_401YNoProcesaNada() throws Exception {
    String update = conIdNuevo("texto");

    webhook(update, SECRETO + "x").andExpect(status().isUnauthorized());

    procesador.esperarCola(ESPERA);
    verify(conversacion, never()).recibir(any(), any());
    assertThat(recibidos.existsByCanalAndIdExterno(CanalReclamo.TELEGRAM, idDe(update))).isFalse();
  }

  @Test
  void headerCorrecto_200YLaConversacionRecibeElMensajeNormalizado() throws Exception {
    String update = conIdNuevo("texto");

    webhook(update, SECRETO).andExpect(status().isOk()).andExpect(content().string(""));
    procesador.esperarCola(ESPERA);

    ArgumentCaptor<MensajeEntrante> recibido = ArgumentCaptor.forClass(MensajeEntrante.class);
    verify(conversacion).recibir(recibido.capture(), any());
    assertThat(recibido.getValue().canal()).isEqualTo(CanalReclamo.TELEGRAM);
    assertThat(recibido.getValue().idChat()).isEqualTo(CHAT);
    assertThat(recibido.getValue().idExterno()).isEqualTo(idDe(update));
    assertThat(recibido.getValue().contenido()).isEqualTo(new Texto("La roja del cruce no prende"));
  }

  // --- Repetidos ---

  @Test
  void repetido_losDosResponden200YSeProcesaUnaVez() throws Exception {
    String update = conIdNuevo("texto");

    webhook(update, SECRETO).andExpect(status().isOk());
    webhook(update, SECRETO).andExpect(status().isOk());
    procesador.esperarCola(ESPERA);

    verify(conversacion, times(1)).recibir(any(), any());
  }

  @Test
  void dosSimultaneos_losDosResponden200YHayUnSoloProcesoYUnaFila() throws Exception {
    String update = conIdNuevo("texto");
    CountDownLatch largada = new CountDownLatch(1);
    Callable<Integer> pedido =
        () -> {
          largada.await();
          return webhook(update, SECRETO).andReturn().getResponse().getStatus();
        };
    ExecutorService hilos = Executors.newFixedThreadPool(2);
    try {
      Future<Integer> uno = hilos.submit(pedido);
      Future<Integer> otro = hilos.submit(pedido);
      largada.countDown();

      assertThat(List.of(uno.get(10, TimeUnit.SECONDS), otro.get(10, TimeUnit.SECONDS)))
          .containsExactly(200, 200);
    } finally {
      hilos.shutdownNow();
    }
    procesador.esperarCola(ESPERA);

    verify(conversacion, times(1)).recibir(any(), any());
    assertThat(recibidos.countByCanalAndIdExterno(CanalReclamo.TELEGRAM, idDe(update)))
        .isEqualTo(1);
  }

  // --- Cuerpos que no se procesan ---

  @Test
  void cuerpoQueNoSeEntiende_200YNada(CapturedOutput salida) throws Exception {
    webhook("esto no es JSON", SECRETO).andExpect(status().isOk());
    procesador.esperarCola(ESPERA);

    verify(conversacion, never()).recibir(any(), any());
    assertThat(salida.getOut()).contains("Update de Telegram que no se entiende");
  }

  @Test
  void updateIgnorado_200YNada() throws Exception {
    webhook(conIdNuevo("grupo"), SECRETO).andExpect(status().isOk());
    webhook(conIdNuevo("editado"), SECRETO).andExpect(status().isOk());
    webhook(conIdNuevo("callback_sin_mensaje"), SECRETO).andExpect(status().isOk());
    procesador.esperarCola(ESPERA);

    verify(conversacion, never()).recibir(any(), any());
  }

  @Test
  void cuerpoDeMasDe1Mb_200SinProcesarYWarnSinElContenido(CapturedOutput salida) throws Exception {
    String enorme =
        "{\"marca\":\"CONTENIDO-PRIVADO\",\"relleno\":\"" + "x".repeat(1024 * 1024) + "\"}";

    webhook(enorme, SECRETO).andExpect(status().isOk());
    procesador.esperarCola(ESPERA);

    verify(conversacion, never()).recibir(any(), any());
    assertThat(salida.getOut())
        .contains("Update de Telegram de más de 1 MB")
        .doesNotContain("CONTENIDO-PRIVADO");
  }

  // --- No admitidos y botones ---

  @Test
  void sticker_seExplicaQuePuedeMandar() throws Exception {
    doNothing().when(cliente).sendMessage(any());

    webhook(conIdNuevo("sticker"), SECRETO).andExpect(status().isOk());
    procesador.esperarCola(ESPERA);

    verify(cliente)
        .sendMessage(
            argThat(
                cuerpo ->
                    CHAT.equals(cuerpo.get("chat_id"))
                        && "Por ahora puedo recibir texto, fotos y tu ubicación."
                            .equals(cuerpo.get("text"))));
    verify(conversacion, never()).recibir(any(), any());
  }

  @Test
  void callback_seConfirmaYDespuesLaEleccionLlegaALaConversacion() throws Exception {
    doNothing().when(cliente).answerCallbackQuery(any());
    doNothing().when(cliente).sendMessage(any());

    webhook(conIdNuevo("callback"), SECRETO).andExpect(status().isOk());
    procesador.esperarCola(ESPERA);

    InOrder orden = inOrder(cliente, conversacion);
    orden.verify(cliente).answerCallbackQuery("cb-ficticio-1");
    orden.verify(conversacion).recibir(argThat(m -> eleccion(m, "SI")), any());
  }

  @Test
  void callbackConConfirmacionQueFalla_laEleccionLlegaIgual(CapturedOutput salida)
      throws Exception {
    doThrow(new CanalNoDisponibleException(CanalReclamo.TELEGRAM, "answerCallbackQuery", 400))
        .when(cliente)
        .answerCallbackQuery(eq("cb-ficticio-1"));
    doNothing().when(cliente).sendMessage(any());

    webhook(conIdNuevo("callback"), SECRETO).andExpect(status().isOk());
    procesador.esperarCola(ESPERA);

    verify(conversacion).recibir(argThat(m -> eleccion(m, "SI")), any());
    assertThat(salida.getOut())
        .contains("No se pudo confirmar la elección del mensaje")
        .contains("status 400");
  }

  // --- Logs ---

  /**
   * La respuesta falla de verdad (la API de Telegram no está): queda un WARN con el reclamo, sin el
   * token, sin la URL, sin el texto del mensaje y sin el id del chat.
   */
  @Test
  void respuestaQueFalla_avisoEnElLogSinTokenNiDatosPersonales(CapturedOutput salida)
      throws Exception {
    webhook(conIdNuevo("texto"), SECRETO).andExpect(status().isOk());
    procesador.esperarCola(ESPERA);

    assertThat(salida.getOut())
        .contains("No se pudo enviar la respuesta del reclamo")
        .contains("sendMessage")
        .doesNotContain(TOKEN)
        .doesNotContain("AAF-token")
        .doesNotContain("/bot")
        .doesNotContain("La roja del cruce")
        .doesNotContain(CHAT);
  }

  // --- La excepción de CSRF es solo para esa ruta y ese método ---

  @Test
  void otrasRutasYMetodos_sinSesionNiCsrf_403() throws Exception {
    String update = conIdNuevo("texto");

    for (String otra : List.of(RUTA + "/", RUTA + "/otra", "/api/v1/canales/telegram")) {
      mvc.perform(
              post(otra)
                  .contentType(MediaType.APPLICATION_JSON)
                  .header(HEADER, SECRETO)
                  .content(update))
          .andExpect(status().isForbidden())
          .andExpect(jsonPath("$.type").value("/errores/csrf"));
    }
    mvc.perform(
            put(RUTA)
                .contentType(MediaType.APPLICATION_JSON)
                .header(HEADER, SECRETO)
                .content(update))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.type").value("/errores/csrf"));
  }

  // --- Ayudas ---

  private ResultActions webhook(String cuerpo, String secreto) throws Exception {
    return mvc.perform(
        post(RUTA).contentType(MediaType.APPLICATION_JSON).header(HEADER, secreto).content(cuerpo));
  }

  private static String idDe(String update) {
    Matcher id = UPDATE_ID.matcher(update);
    assertThat(id.find()).isTrue();
    return id.group(1);
  }

  private static boolean eleccion(MensajeEntrante mensaje, String valor) {
    return mensaje.contenido() instanceof BotonElegido boton && boton.valor().equals(valor);
  }
}
