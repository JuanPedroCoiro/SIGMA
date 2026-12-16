package com.ciemsa.sigma.ot.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.ciemsa.sigma.ot.domain.MotivoPausa;
import org.junit.jupiter.api.Test;

class MapaInstalacionesServiceTest {

  @Test
  void motivosQueReinician_tomaLosQueReinicianElSla() {
    assertThat(MapaInstalacionesService.motivosQueReinician(MotivoPausa.values()))
        .containsExactly("TERCERO");
  }

  @Test
  void motivosQueReinician_sinNinguno_usaUnValorQueNoExiste() {
    assertThat(
            MapaInstalacionesService.motivosQueReinician(MotivoPausa.MATERIALES, MotivoPausa.CLIMA))
        .containsExactly(MapaInstalacionesService.MOTIVO_INEXISTENTE);
  }
}
