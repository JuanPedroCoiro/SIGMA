package com.ciemsa.sigma.reclamos.infrastructure.telegram;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withBadRequest;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withResourceNotFound;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.ciemsa.sigma.reclamos.domain.CanalNoDisponibleException;
import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje.BotonElegido;
import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje.Foto;
import com.ciemsa.sigma.reclamos.domain.FotoRechazadaException;
import com.ciemsa.sigma.reclamos.domain.FotoRechazadaException.Motivo;
import com.ciemsa.sigma.reclamos.domain.FotoRecibida;
import com.ciemsa.sigma.reclamos.domain.Opcion;
import com.ciemsa.sigma.shared.archivos.TipoImagen;
import com.ciemsa.sigma.shared.domain.ReglaNegocioException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/**
 * Cliente y adaptador de Telegram contra {@link MockRestServiceServer} (#183): qué se manda en cada
 * método, el tope de las fotos, el tipo por los bytes y las fallas sin el token.
 */
class CanalTelegramTest {

  static final String TOKEN = "123456789:AAH-ficticio_para_tests";
  static final String API = "https://api.telegram.org";
  private static final String BOT = API + "/bot" + TOKEN;
  private static final String OK = "{\"ok\":true,\"result\":{}}";
  private static final long DIEZ_MB = 10L * 1024 * 1024;
  static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0x10};

  private MockRestServiceServer servidor;
  private CanalTelegram canal;
  private RestClient.Builder builder;

  @BeforeEach
  void setUp() {
    builder = RestClient.builder().baseUrl(API);
    servidor = MockRestServiceServer.bindTo(builder).build();
    canal = new CanalTelegram(new ClienteTelegram(builder, TOKEN), DIEZ_MB);
  }

  @Test
  void enviarTexto_mandaElChatYElTexto() {
    servidor
        .expect(requestTo(BOT + "/sendMessage"))
        .andExpect(method(HttpMethod.POST))
        .andExpect(content().json("{\"chat_id\":\"42\",\"text\":\"hola\"}", true))
        .andRespond(withSuccess(OK, MediaType.APPLICATION_JSON));

    canal.enviarTexto("42", "hola");

    servidor.verify();
  }

  @Test
  void enviarTexto_largo_seCortaEn4096() {
    servidor
        .expect(requestTo(BOT + "/sendMessage"))
        .andExpect(jsonPath("$.text").value("x".repeat(CanalTelegram.LARGO_TEXTO)))
        .andRespond(withSuccess(OK, MediaType.APPLICATION_JSON));

    canal.enviarTexto("42", "x".repeat(CanalTelegram.LARGO_TEXTO + 10));

    servidor.verify();
  }

  @Test
  void enviarOpciones_unBotonPorFilaConSuValor() {
    servidor
        .expect(requestTo(BOT + "/sendMessage"))
        .andExpect(jsonPath("$.text").value("¿Está bien?"))
        .andExpect(jsonPath("$.reply_markup.inline_keyboard[0][0].text").value("Sí"))
        .andExpect(jsonPath("$.reply_markup.inline_keyboard[0][0].callback_data").value("SI"))
        .andExpect(jsonPath("$.reply_markup.inline_keyboard[1][0].text").value("Corregir"))
        .andExpect(jsonPath("$.reply_markup.inline_keyboard[1][0].callback_data").value("NO"))
        .andRespond(withSuccess(OK, MediaType.APPLICATION_JSON));

    canal.enviarOpciones(
        "42", "¿Está bien?", List.of(new Opcion("Sí", "SI"), new Opcion("Corregir", "NO")));

    servidor.verify();
  }

  @Test
  void enviarOpciones_valorDeMasDe64Bytes_noLlamaATelegram() {
    List<Opcion> opciones = List.of(new Opcion("Larga", "ñ".repeat(33)));

    assertThatThrownBy(() -> canal.enviarOpciones("42", "Elegí", opciones))
        .isInstanceOf(ReglaNegocioException.class);
    servidor.verify();
  }

  @Test
  void pedirUbicacion_tecladoConRequestLocation() {
    servidor
        .expect(requestTo(BOT + "/sendMessage"))
        .andExpect(jsonPath("$.reply_markup.keyboard[0][0].request_location").value(true))
        .andExpect(
            jsonPath("$.reply_markup.keyboard[0][0].text").value(CanalTelegram.BOTON_UBICACION))
        .andExpect(jsonPath("$.reply_markup.one_time_keyboard").value(true))
        .andRespond(withSuccess(OK, MediaType.APPLICATION_JSON));

    canal.pedirUbicacion("42", "¿Dónde es?");

    servidor.verify();
  }

  @Test
  void confirmarEleccion_answerCallbackQueryConSuId() {
    servidor
        .expect(requestTo(BOT + "/answerCallbackQuery"))
        .andExpect(content().json("{\"callback_query_id\":\"cb-1\"}", true))
        .andRespond(withSuccess("{\"ok\":true,\"result\":true}", MediaType.APPLICATION_JSON));

    canal.confirmarEleccion(new BotonElegido("SI", "cb-1"));

    servidor.verify();
  }

  @Test
  void confirmarEleccion_sinId_noLlama() {
    canal.confirmarEleccion(new BotonElegido("SI", null));

    servidor.verify();
  }

  @Test
  void descargarFoto_getFileYDescarga_tipoPorLosBytes() {
    esperarGetFile("{\"file_id\":\"f1\",\"file_size\":6,\"file_path\":\"photos/file_1.jpg\"}");
    servidor
        .expect(requestTo(API + "/file/bot" + TOKEN + "/photos/file_1.jpg"))
        .andExpect(method(HttpMethod.GET))
        .andRespond(withSuccess(JPEG, MediaType.IMAGE_PNG));

    FotoRecibida foto = canal.descargarFoto(new Foto("f1", null));

    assertThat(foto.tipo()).isEqualTo(TipoImagen.JPEG);
    assertThat(foto.contenido()).isEqualTo(JPEG);
    servidor.verify();
  }

  @Test
  void descargarFoto_fileSizeDeMasDe10Mb_noDescarga() {
    esperarGetFile(
        "{\"file_id\":\"f1\",\"file_size\":%d,\"file_path\":\"photos/f.jpg\"}"
            .formatted(DIEZ_MB + 1));

    assertThatThrownBy(() -> canal.descargarFoto(new Foto("f1", null)))
        .isInstanceOfSatisfying(
            FotoRechazadaException.class,
            ex -> assertThat(ex.getMotivo()).isEqualTo(Motivo.DEMASIADO_GRANDE));
    servidor.verify();
  }

  @Test
  void descargarFoto_sinFileSizeYMasGrandeQueElTope_seRechaza() {
    CanalTelegram conTopeChico = new CanalTelegram(new ClienteTelegram(builder, TOKEN), 1024);
    byte[] grande = new byte[2048];
    System.arraycopy(JPEG, 0, grande, 0, JPEG.length);
    esperarGetFile("{\"file_id\":\"f1\",\"file_path\":\"photos/f.jpg\"}");
    servidor
        .expect(requestTo(API + "/file/bot" + TOKEN + "/photos/f.jpg"))
        .andRespond(withSuccess(grande, MediaType.IMAGE_JPEG));

    assertThatThrownBy(() -> conTopeChico.descargarFoto(new Foto("f1", null)))
        .isInstanceOfSatisfying(
            FotoRechazadaException.class,
            ex -> assertThat(ex.getMotivo()).isEqualTo(Motivo.DEMASIADO_GRANDE));
  }

  @Test
  void descargarFoto_noEsImagenAunqueTelegramDigaJpeg_seRechaza() {
    esperarGetFile("{\"file_id\":\"f1\",\"file_size\":8,\"file_path\":\"photos/f.jpg\"}");
    servidor
        .expect(requestTo(API + "/file/bot" + TOKEN + "/photos/f.jpg"))
        .andRespond(
            withSuccess("%PDF-1.7".getBytes(StandardCharsets.US_ASCII), MediaType.IMAGE_JPEG));

    assertThatThrownBy(() -> canal.descargarFoto(new Foto("f1", null)))
        .isInstanceOfSatisfying(
            FotoRechazadaException.class,
            ex -> assertThat(ex.getMotivo()).isEqualTo(Motivo.NO_ES_IMAGEN));
  }

  @Test
  void descargarFoto_rutaRara_noDescarga() {
    esperarGetFile("{\"file_id\":\"f1\",\"file_path\":\"../../etc/passwd\"}");

    assertThatThrownBy(() -> canal.descargarFoto(new Foto("f1", null)))
        .isInstanceOf(CanalNoDisponibleException.class);
    servidor.verify();
  }

  @Test
  void descargarFoto_descargaQueDa404_fallaSinElToken() {
    esperarGetFile("{\"file_id\":\"f1\",\"file_path\":\"photos/f.jpg\"}");
    servidor
        .expect(requestTo(API + "/file/bot" + TOKEN + "/photos/f.jpg"))
        .andRespond(withResourceNotFound());

    assertThatThrownBy(() -> canal.descargarFoto(new Foto("f1", null)))
        .isInstanceOfSatisfying(
            CanalNoDisponibleException.class,
            ex -> {
              assertThat(ex.getStatus()).isEqualTo(404);
              assertSinToken(ex);
            });
  }

  @Test
  void error400_fallaConElStatusYSinElToken() {
    servidor
        .expect(requestTo(BOT + "/sendMessage"))
        .andRespond(
            withBadRequest()
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"ok\":false,\"error_code\":400,\"description\":\"chat not found\"}"));

    assertThatThrownBy(() -> canal.enviarTexto("42", "hola"))
        .isInstanceOfSatisfying(
            CanalNoDisponibleException.class,
            ex -> {
              assertThat(ex.getStatus()).isEqualTo(400);
              assertThat(ex.getOperacion()).isEqualTo("sendMessage");
              assertSinToken(ex);
            });
  }

  @Test
  void error500_fallaConElStatusYSinElToken() {
    servidor.expect(requestTo(BOT + "/sendMessage")).andRespond(withServerError());

    assertThatThrownBy(() -> canal.enviarTexto("42", "hola"))
        .isInstanceOfSatisfying(
            CanalNoDisponibleException.class,
            ex -> {
              assertThat(ex.getStatus()).isEqualTo(500);
              assertSinToken(ex);
            });
  }

  @Test
  void okFalseCon200_falla() {
    servidor
        .expect(requestTo(BOT + "/sendMessage"))
        .andRespond(withSuccess("{\"ok\":false}", MediaType.APPLICATION_JSON));

    assertThatThrownBy(() -> canal.enviarTexto("42", "hola"))
        .isInstanceOf(CanalNoDisponibleException.class);
  }

  @Test
  void timeout_fallaSinStatusYSinElToken() {
    servidor
        .expect(requestTo(BOT + "/sendMessage"))
        .andRespond(withException(new SocketTimeoutException("Read timed out")));

    assertThatThrownBy(() -> canal.enviarTexto("42", "hola"))
        .isInstanceOfSatisfying(
            CanalNoDisponibleException.class,
            ex -> {
              assertThat(ex.getStatus()).isNull();
              assertSinToken(ex);
            });
  }

  private void esperarGetFile(String resultado) {
    servidor
        .expect(requestTo(BOT + "/getFile"))
        .andExpect(content().json("{\"file_id\":\"f1\"}", true))
        .andRespond(
            withSuccess("{\"ok\":true,\"result\":" + resultado + "}", MediaType.APPLICATION_JSON));
  }

  /** Ni el token ni la URL de la API en el mensaje, en las causas ni en el stack trace impreso. */
  static void assertSinToken(Throwable ex) {
    StringWriter impreso = new StringWriter();
    ex.printStackTrace(new PrintWriter(impreso));
    assertThat(ex.getCause()).isNull();
    assertThat(impreso.toString())
        .doesNotContain(TOKEN)
        .doesNotContain("AAH-ficticio")
        .doesNotContain("api.telegram.org")
        .doesNotContain("/bot");
  }
}
