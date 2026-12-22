package com.ciemsa.sigma.reclamos.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ciemsa.sigma.reclamos.domain.CanalMensajeria;
import com.ciemsa.sigma.reclamos.domain.CanalReclamo;
import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje.Texto;
import com.ciemsa.sigma.reclamos.domain.MensajeEntrante;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class CanalesMensajeriaTest {

  @Test
  void de_canalHabilitado_devuelveSuAdaptador() {
    CanalMensajeria simulado = canal(CanalReclamo.SIMULADO);
    CanalesMensajeria canales = new CanalesMensajeria(List.of(simulado));

    assertThat(canales.de(CanalReclamo.SIMULADO)).isSameAs(simulado);
    assertThat(canales.habilitado(CanalReclamo.TELEGRAM)).isFalse();
  }

  @Test
  void de_canalDeshabilitado_falla() {
    CanalesMensajeria canales = new CanalesMensajeria(List.of());

    assertThatThrownBy(() -> canales.de(CanalReclamo.TELEGRAM))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("TELEGRAM");
  }

  @Test
  void nuevo_dosAdaptadoresDelMismoCanal_falla() {
    List<CanalMensajeria> dos = List.of(canal(CanalReclamo.SIMULADO), canal(CanalReclamo.SIMULADO));

    assertThatThrownBy(() -> new CanalesMensajeria(dos)).isInstanceOf(IllegalStateException.class);
  }

  @Test
  void receptorProvisorio_contestaElTextoFijoAlMismoChat() {
    CanalMensajeria canal = canal(CanalReclamo.SIMULADO);
    MensajeEntrante mensaje =
        new MensajeEntrante(
            CanalReclamo.SIMULADO, "chat-1", "ext-1", Instant.EPOCH, new Texto("hola"));

    new ReceptorMensajesProvisorio().recibir(mensaje, canal);

    verify(canal).enviarTexto("chat-1", ReceptorMensajesProvisorio.RESPUESTA);
  }

  private static CanalMensajeria canal(CanalReclamo canalReclamo) {
    CanalMensajeria canal = mock(CanalMensajeria.class);
    when(canal.canal()).thenReturn(canalReclamo);
    return canal;
  }
}
