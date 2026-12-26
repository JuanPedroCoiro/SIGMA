package com.ciemsa.sigma.reclamos.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.anything;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withRawStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.ciemsa.sigma.reclamos.domain.DatoReclamo;
import com.ciemsa.sigma.reclamos.domain.ModeloIA;
import com.ciemsa.sigma.reclamos.infrastructure.ia.ModeloIAAnthropic;
import com.ciemsa.sigma.reclamos.infrastructure.ia.PropiedadesIa;
import com.ciemsa.sigma.reclamos.infrastructure.ia.PropiedadesIa.Proveedor;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * El intérprete con el adaptador real (#184), contra un servidor simulado: lo que sale de la app
 * hacia el proveedor, lo que se suma al gasto y lo que queda en el log.
 */
@ExtendWith(OutputCaptureExtension.class)
class InterpreteMensajesAnthropicTest {

  private static final String CLAVE = "clave-ficticia-para-tests";

  private final JsonMapper json = new JsonMapper();
  private final GastoModeloService gasto = mock(GastoModeloService.class);
  private MockRestServiceServer servidor;
  private InterpreteMensajes interprete;

  @BeforeEach
  void setUp() {
    RestClient.Builder builder = RestClient.builder().baseUrl("https://api.anthropic.com");
    servidor = MockRestServiceServer.bindTo(builder).build();
    StaticListableBeanFactory beans = new StaticListableBeanFactory();
    beans.addBean("modelo", new ModeloIAAnthropic(builder, json, CLAVE, "claude-haiku-5-5"));
    PropiedadesIa propiedades =
        new PropiedadesIa(
            Proveedor.ANTHROPIC,
            Duration.ofSeconds(8),
            BigDecimal.TEN,
            BigDecimal.ONE,
            BigDecimal.ONE,
            CLAVE,
            "claude-haiku-5-5");
    interprete =
        new InterpreteMensajes(
            beans.getBeanProvider(ModeloIA.class),
            new LectorRespuestaModelo(json),
            gasto,
            propiedades);
    when(gasto.quedaMargen()).thenReturn(true);
  }

  @Test
  void pedido_textoTapadoYNadaDelChat() {
    AtomicReference<String> cuerpo = new AtomicReference<>();
    servidor
        .expect(anything())
        .andExpect(p -> cuerpo.set(((MockClientHttpRequest) p).getBodyAsString()))
        .andRespond(
            withSuccess(
                respuesta("end_turn", "{\\\"instalacion\\\":\\\"DEV-004\\\"}"),
                MediaType.APPLICATION_JSON));

    DatosInterpretados datos =
        interprete.interpretar(
            "no anda el DEV-004, soy del 099 123 456, CI 1.234.567-8, ana@example.com",
            DatoReclamo.DONDE);

    assertThat(datos).isEqualTo(new DatosInterpretados("DEV-004", null, null));
    JsonNode pedido = json.readTree(cuerpo.get());
    // Solo estos campos: no hay dónde vaya el chat, el nombre ni el teléfono
    assertThat(pedido.propertyNames())
        .containsExactlyInAnyOrder(
            "model", "max_tokens", "thinking", "system", "messages", "output_config");
    JsonNode dato = json.readTree(pedido.path("messages").path(0).path("content").asString());
    assertThat(dato.propertyNames()).containsExactly("pregunta", "mensaje");
    assertThat(dato.path("mensaje").asString())
        .isEqualTo("no anda el DEV-004, soy del [teléfono], CI [cédula], [correo]");
    verify(gasto).registrar(700, 45);
  }

  @Test
  void rechazada_sumaLosTokensYSigueSinDatos() {
    servidor
        .expect(anything())
        .andRespond(withSuccess(respuesta("refusal", ""), MediaType.APPLICATION_JSON));

    assertThat(interprete.interpretar("no anda", null)).isEqualTo(DatosInterpretados.NADA);

    verify(gasto).registrar(700, 45);
  }

  @Test
  void claveInvalida_elLogDiceElStatusSinLaClaveNiElTexto(CapturedOutput salida) {
    servidor.expect(anything()).andRespond(withRawStatus(401).body("rompieron todo " + CLAVE));

    assertThat(interprete.interpretar("rompieron todo", null)).isEqualTo(DatosInterpretados.NADA);

    verify(gasto).registrar(0, 0);
    assertThat(salida.getAll())
        .contains("status 401")
        .doesNotContain(CLAVE)
        .doesNotContain("rompieron todo");
  }

  @Test
  void topeAlcanzado_noLlama() {
    when(gasto.quedaMargen()).thenReturn(false);

    assertThat(interprete.interpretar("no anda", null)).isEqualTo(DatosInterpretados.NADA);

    // Sin pedidos esperados, cualquier llamada habría fallado y sumado al gasto
    verify(gasto, never()).registrar(anyLong(), anyLong());
  }

  private static String respuesta(String motivo, String texto) {
    return """
        {"content":[{"type":"text","text":"%s"}],"stop_reason":"%s",
         "usage":{"input_tokens":700,"output_tokens":45}}
        """
        .formatted(texto, motivo);
  }
}
