package com.ciemsa.sigma.reclamos.infrastructure.telegram;

import static com.ciemsa.sigma.reclamos.infrastructure.telegram.UpdatesDePrueba.leer;
import static org.assertj.core.api.Assertions.assertThat;

import com.ciemsa.sigma.reclamos.domain.CanalReclamo;
import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje.BotonElegido;
import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje.Foto;
import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje.NoAdmitido;
import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje.Texto;
import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje.Ubicacion;
import com.ciemsa.sigma.reclamos.domain.MensajeEntrante;
import com.ciemsa.sigma.reclamos.infrastructure.telegram.ResultadoUpdate.Ignorado;
import com.ciemsa.sigma.reclamos.infrastructure.telegram.ResultadoUpdate.Mensaje;
import com.ciemsa.sigma.reclamos.infrastructure.telegram.ResultadoUpdate.NoEntendido;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;

/** Normalización de cada tipo de update, con JSON inventados (#183). */
class NormalizadorTelegramTest {

  private static final Instant AHORA = Instant.parse("2026-12-21T13:00:00Z");

  private final NormalizadorTelegram normalizador =
      new NormalizadorTelegram(JsonMapper.builder().build(), Clock.fixed(AHORA, ZoneOffset.UTC));

  @Test
  void texto() {
    MensajeEntrante mensaje = mensaje("texto");

    assertThat(mensaje.canal()).isEqualTo(CanalReclamo.TELEGRAM);
    assertThat(mensaje.idChat()).isEqualTo("4242001");
    assertThat(mensaje.idExterno()).isEqualTo("900000001");
    assertThat(mensaje.enviadoEn()).isEqualTo(Instant.ofEpochSecond(1797000000));
    assertThat(mensaje.contenido()).isEqualTo(new Texto("La roja del cruce no prende"));
  }

  @Test
  void foto_laMasGrandeConLaLeyenda() {
    assertThat(mensaje("foto").contenido())
        .isEqualTo(new Foto("foto-grande", "Así está el semáforo"));
  }

  @Test
  void ubicacion_conSeisDecimales() {
    Ubicacion ubicacion = (Ubicacion) mensaje("ubicacion").contenido();

    assertThat(ubicacion.latitud()).isEqualByComparingTo("-34.901112");
    assertThat(ubicacion.longitud()).isEqualByComparingTo("-56.164500");
  }

  @Test
  void venue_esUnaUbicacion() {
    assertThat(mensaje("venue").contenido()).isInstanceOf(Ubicacion.class);
  }

  @Test
  void callback_esLaOpcionElegidaConSuId() {
    MensajeEntrante mensaje = mensaje("callback");

    assertThat(mensaje.contenido()).isEqualTo(new BotonElegido("SI", "cb-ficticio-1"));
    assertThat(mensaje.idChat()).isEqualTo("4242001");
    assertThat(mensaje.enviadoEn()).isEqualTo(AHORA);
  }

  @Test
  void callbackSinMensaje_seIgnoraSinError() {
    assertThat(normalizador.normalizar(leer("callback_sin_mensaje"))).isInstanceOf(Ignorado.class);
  }

  @ParameterizedTest
  @ValueSource(strings = {"sticker", "voz", "documento"})
  void otrosTipos_noAdmitidos(String update) {
    assertThat(mensaje(update).contenido()).isInstanceOf(NoAdmitido.class);
  }

  @ParameterizedTest
  @ValueSource(strings = {"grupo", "canal", "editado"})
  void gruposCanalesYEditados_seIgnoran(String update) {
    assertThat(normalizador.normalizar(leer(update))).isInstanceOf(Ignorado.class);
  }

  @Test
  void camposDesconocidos_noMolestan() {
    assertThat(mensaje("campos_desconocidos").contenido()).isEqualTo(new Texto("hola"));
  }

  @Test
  void sinUpdateId_noSeEntiende() {
    assertThat(normalizador.normalizar(leer("sin_update_id"))).isInstanceOf(NoEntendido.class);
  }

  @ParameterizedTest
  @ValueSource(strings = {"esto no es JSON", "{\"update_id\": ", "[1, 2]", "42", "", "null"})
  void cuerpoQueNoSeEntiende(String cuerpo) {
    assertThat(normalizador.normalizar(cuerpo)).isInstanceOf(NoEntendido.class);
  }

  @Test
  void ubicacionFueraDeRango_noSeEntiende() {
    String cuerpo =
        """
        {"update_id": 1, "message": {"chat": {"id": 5, "type": "private"}, "date": 1,
         "location": {"latitude": 95.0, "longitude": 0}}}
        """;

    assertThat(normalizador.normalizar(cuerpo)).isInstanceOf(NoEntendido.class);
  }

  @Test
  void updateDeOtroTipo_seIgnora() {
    assertThat(normalizador.normalizar("{\"update_id\": 7, \"my_chat_member\": {}}"))
        .isInstanceOf(Ignorado.class);
  }

  @Test
  void motivos_noLlevanElContenido() {
    assertThat(normalizador.normalizar(leer("grupo")).toString()).doesNotContain("hola bot");
  }

  private MensajeEntrante mensaje(String update) {
    ResultadoUpdate resultado = normalizador.normalizar(leer(update));
    assertThat(resultado).isInstanceOf(Mensaje.class);
    return ((Mensaje) resultado).mensaje();
  }
}
