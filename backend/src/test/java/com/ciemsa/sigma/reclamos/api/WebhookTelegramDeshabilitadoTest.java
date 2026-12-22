package com.ciemsa.sigma.reclamos.api;

import static com.ciemsa.sigma.reclamos.api.CanalSimuladoControllerTest.en;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ciemsa.sigma.TestcontainersConfiguration;
import com.ciemsa.sigma.reclamos.infrastructure.telegram.CanalTelegram;
import com.ciemsa.sigma.reclamos.infrastructure.telegram.UpdatesDePrueba;
import com.ciemsa.sigma.shared.seguridad.Rol;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * Con Telegram apagado (el valor por defecto) la app arranca sin su configuración y el webhook no
 * existe (#183). Y la excepción de CSRF no alcanza a ninguna otra ruta.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class WebhookTelegramDeshabilitadoTest {

  @Autowired private WebApplicationContext context;

  private MockMvc mvc;

  @BeforeEach
  void setUp() {
    mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
  }

  @Test
  void deshabilitado_sinBeansDeTelegramYElWebhookDa404() throws Exception {
    assertThat(context.getBeanNamesForType(CanalTelegram.class)).isEmpty();
    assertThat(context.getBeanNamesForType(WebhookTelegramController.class)).isEmpty();

    mvc.perform(
            post(WebhookTelegramController.RUTA)
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-Telegram-Bot-Api-Secret-Token", "cualquiera")
                .content(UpdatesDePrueba.conIdNuevo("texto")))
        .andExpect(status().isNotFound());
  }

  /** Un POST cualquiera con sesión y sin token CSRF sigue rechazado. */
  @Test
  void otroPostSinTokenCsrf_403() throws Exception {
    mvc.perform(post("/api/v1/ordenes/1/iniciar").with(user(en(Rol.TECNICO))))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.type").value("/errores/csrf"));
    mvc.perform(
            post("/api/v1/canales/simulado/mensajes")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"idChat\":\"x\",\"texto\":\"hola\"}")
                .with(user(en(Rol.OPERADOR))))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.type").value("/errores/csrf"));
  }
}
