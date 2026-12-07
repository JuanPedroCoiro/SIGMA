package com.ciemsa.sigma.shared.configuracion;

import static org.assertj.core.api.Assertions.assertThat;

import com.ciemsa.sigma.shared.configuracion.FrontendConfig.RutasDeReact;
import org.junit.jupiter.api.Test;

/** Qué rutas devuelven index.html cuando no son un archivo del frontend (#96). */
class FrontendConfigTest {

  @Test
  void rutasDeReact_devuelvenElIndice() {
    assertThat(RutasDeReact.esRutaDeReact("")).isTrue();
    assertThat(RutasDeReact.esRutaDeReact("ordenes/4")).isTrue();
    assertThat(RutasDeReact.esRutaDeReact("usuarios/3/editar")).isTrue();
  }

  @Test
  void apiActuatorYArchivos_noDevuelvenElIndice() {
    assertThat(RutasDeReact.esRutaDeReact("api/v1/no-existe")).isFalse();
    assertThat(RutasDeReact.esRutaDeReact("actuator/info")).isFalse();
    assertThat(RutasDeReact.esRutaDeReact("assets/no-existe.js")).isFalse();
    assertThat(RutasDeReact.esRutaDeReact("favicon.ico")).isFalse();
  }
}
