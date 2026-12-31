package com.ciemsa.sigma.reclamos.api;

import static com.ciemsa.sigma.reclamos.api.CanalSimuladoControllerTest.MENSAJES;
import static com.ciemsa.sigma.reclamos.api.CanalSimuladoControllerTest.SIMULADO;
import static com.ciemsa.sigma.reclamos.api.CanalSimuladoControllerTest.en;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ciemsa.sigma.TestcontainersConfiguration;
import com.ciemsa.sigma.reclamos.infrastructure.simulado.CanalSimulado;
import com.ciemsa.sigma.shared.seguridad.Rol;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/** Apagado (el valor por defecto en el servidor), el canal simulado no existe: 404 (#183). */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = "sigma.canales.simulado.habilitado=false")
class CanalSimuladoDeshabilitadoTest {

  @Autowired private WebApplicationContext context;

  @Test
  void deshabilitado_noHayCanalNiEndpoints() throws Exception {
    var mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();

    assertThat(context.getBeanNamesForType(CanalSimulado.class)).isEmpty();
    mvc.perform(
            post(MENSAJES)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"idChat\":\"x\",\"texto\":\"hola\"}")
                .with(user(en(Rol.OPERADOR)))
                .with(csrf()))
        .andExpect(status().isNotFound());
    mvc.perform(get(SIMULADO + "/chats/x/respuestas").with(user(en(Rol.OPERADOR))))
        .andExpect(status().isNotFound());
  }
}
