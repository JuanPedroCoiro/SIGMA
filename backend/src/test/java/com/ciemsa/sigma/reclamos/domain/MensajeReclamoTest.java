package com.ciemsa.sigma.reclamos.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class MensajeReclamoTest {

  private static final String EMOJI = "\uD83D\uDC4D";

  @Test
  void nuevo_conUnEmojiJustoEnElCorte_loSacaEntero() {
    String texto = "a".repeat(3999) + EMOJI + " y sigue";

    assertThat(guardado(texto)).isEqualTo("a".repeat(3999));
  }

  @Test
  void nuevo_conUnEmojiJustoAntesDelCorte_loConserva() {
    String texto = "a".repeat(3998) + EMOJI + " y sigue";

    assertThat(guardado(texto)).isEqualTo("a".repeat(3998) + EMOJI);
  }

  @Test
  void nuevo_con4000Exactos_noCorta() {
    assertThat(guardado("a".repeat(4000))).hasSize(4000);
  }

  private static String guardado(String texto) {
    return MensajeReclamo.nuevo(1L, AutorMensaje.PERSONA, TipoMensaje.TEXTO, texto, Instant.EPOCH)
        .getTexto();
  }
}
