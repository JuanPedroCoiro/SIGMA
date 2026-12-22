package com.ciemsa.sigma.reclamos.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje.BotonElegido;
import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje.Foto;
import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje.Texto;
import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje.Ubicacion;
import com.ciemsa.sigma.shared.domain.ReglaNegocioException;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class MensajeEntranteTest {

  private static final Instant AHORA = Instant.parse("2026-12-21T13:00:00Z");
  private static final Texto HOLA = new Texto("hola");

  @Test
  void nuevo_conDatosValidos_seCrea() {
    MensajeEntrante mensaje =
        new MensajeEntrante(CanalReclamo.SIMULADO, "chat-1", "ext-1", AHORA, HOLA);

    assertThat(mensaje.contenido()).isEqualTo(HOLA);
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {"  "})
  void nuevo_sinIdChat_lanzaReglaNegocio(String idChat) {
    assertThatThrownBy(
            () -> new MensajeEntrante(CanalReclamo.SIMULADO, idChat, "ext-1", AHORA, HOLA))
        .isInstanceOf(ReglaNegocioException.class);
  }

  @Test
  void nuevo_idExternoDeMasDe100_lanzaReglaNegocio() {
    String largo = "x".repeat(MensajeEntrante.LARGO_ID + 1);

    assertThatThrownBy(() -> new MensajeEntrante(CanalReclamo.SIMULADO, "c", largo, AHORA, HOLA))
        .isInstanceOf(ReglaNegocioException.class);
  }

  @Test
  void toString_noMuestraElChatNiElContenido() {
    MensajeEntrante mensaje =
        new MensajeEntrante(
            CanalReclamo.TELEGRAM, "chat-secreto", "ext-1", AHORA, new Texto("texto privado"));

    assertThat(mensaje.toString())
        .doesNotContain("chat-secreto")
        .doesNotContain("texto privado")
        .contains("ext-1");
  }

  @Test
  void texto_vacio_lanzaReglaNegocio() {
    assertThatThrownBy(() -> new Texto(" ")).isInstanceOf(ReglaNegocioException.class);
  }

  @Test
  void foto_leyendaEnBlanco_quedaNull() {
    assertThat(new Foto("archivo-1", "  ").leyenda()).isNull();
    assertThat(new Foto("archivo-1", " semáforo ").leyenda()).isEqualTo("semáforo");
  }

  @Test
  void boton_sinValor_lanzaReglaNegocio() {
    assertThatThrownBy(() -> new BotonElegido("", "cb-1"))
        .isInstanceOf(ReglaNegocioException.class);
  }

  @Test
  void ubicacion_redondeaASeisDecimales() {
    Ubicacion ubicacion = new Ubicacion(new BigDecimal("-34.90111149"), new BigDecimal("-56.1645"));

    assertThat(ubicacion.latitud()).isEqualByComparingTo("-34.901111");
    assertThat(ubicacion.latitud().scale()).isEqualTo(6);
    assertThat(ubicacion.longitud().scale()).isEqualTo(6);
  }

  @ParameterizedTest
  @CsvSource({"90.1, 0", "-90.1, 0", "0, 180.1", "0, -180.1"})
  void ubicacion_fueraDeRango_lanzaReglaNegocio(String latitud, String longitud) {
    assertThatThrownBy(() -> new Ubicacion(new BigDecimal(latitud), new BigDecimal(longitud)))
        .isInstanceOf(ReglaNegocioException.class);
  }

  @Test
  void ubicacion_enElBorde_seAcepta() {
    assertThat(new Ubicacion(BigDecimal.valueOf(-90), BigDecimal.valueOf(180)).latitud())
        .isEqualByComparingTo("-90");
  }

  @Test
  void ubicacion_sinLongitud_lanzaReglaNegocio() {
    assertThatThrownBy(() -> new Ubicacion(BigDecimal.ONE, null))
        .isInstanceOf(ReglaNegocioException.class);
  }

  @Test
  void opcion_sinEtiqueta_lanzaReglaNegocio() {
    assertThatThrownBy(() -> new Opcion(" ", "SI")).isInstanceOf(ReglaNegocioException.class);
  }
}
