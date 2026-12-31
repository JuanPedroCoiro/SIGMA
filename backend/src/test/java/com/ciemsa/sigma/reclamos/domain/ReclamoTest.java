package com.ciemsa.sigma.reclamos.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ciemsa.sigma.shared.domain.ReglaNegocioException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;

class ReclamoTest {

  private static final Instant AHORA = Instant.parse("2026-12-19T13:00:00Z");
  private static final Long INCIDENTE = 7L;
  private static final Long OPERADOR = 3L;

  // --- Nacimiento ---

  @Test
  void iniciar_quedaEnConversacionConElPrimerMensaje() {
    Reclamo reclamo = Reclamo.iniciar(CanalReclamo.TELEGRAM, "12345", AHORA);

    assertThat(reclamo.getEstado()).isEqualTo(EstadoReclamo.EN_CONVERSACION);
    assertThat(reclamo.getUltimoMensajeEn()).isEqualTo(AHORA);
    assertThat(reclamo.getConfirmadoEn()).isNull();
  }

  // --- Confirmar (CU-23 paso 8) ---

  @Test
  void confirmar_conDatos_pasaAPorRevisar() {
    Reclamo reclamo = conDatos();

    reclamo.confirmar(AHORA);

    assertThat(reclamo.getEstado()).isEqualTo(EstadoReclamo.POR_REVISAR);
    assertThat(reclamo.getConfirmadoEn()).isEqualTo(AHORA);
  }

  @Test
  void confirmar_soloConDireccion_alcanza() {
    Reclamo reclamo = Reclamo.iniciar(CanalReclamo.SIMULADO, "1", AHORA);
    ReflectionTestUtils.setField(reclamo, "descripcion", "No prende la verde");
    ReflectionTestUtils.setField(reclamo, "direccion", "Av. Italia y Comercio");

    reclamo.confirmar(AHORA);

    assertThat(reclamo.getEstado()).isEqualTo(EstadoReclamo.POR_REVISAR);
  }

  @Test
  void confirmar_sinDescripcion_rechaza() {
    Reclamo reclamo = Reclamo.iniciar(CanalReclamo.TELEGRAM, "1", AHORA);
    ReflectionTestUtils.setField(reclamo, "idInstalacion", 10L);

    assertThatThrownBy(() -> reclamo.confirmar(AHORA))
        .isInstanceOf(ReglaNegocioException.class)
        .hasMessageContaining("qué pasó");
    assertThat(reclamo.getEstado()).isEqualTo(EstadoReclamo.EN_CONVERSACION);
  }

  @Test
  void confirmar_sinInstalacionUbicacionNiDireccion_rechaza() {
    Reclamo reclamo = Reclamo.iniciar(CanalReclamo.TELEGRAM, "1", AHORA);
    ReflectionTestUtils.setField(reclamo, "descripcion", "Semáforo apagado");

    assertThatThrownBy(() -> reclamo.confirmar(AHORA))
        .isInstanceOf(ReglaNegocioException.class)
        .hasMessageContaining("instalación");
  }

  // --- Abandonar (CU-23 *a) ---

  @Test
  void abandonar_enConversacion_quedaAbandonado() {
    Reclamo reclamo = Reclamo.iniciar(CanalReclamo.TELEGRAM, "1", AHORA);

    reclamo.abandonar(AHORA);

    assertThat(reclamo.getEstado()).isEqualTo(EstadoReclamo.ABANDONADO);
  }

  @Test
  void debeAbandonarse_alCumplirLos30Minutos() {
    Reclamo reclamo = Reclamo.iniciar(CanalReclamo.TELEGRAM, "1", AHORA);

    assertThat(reclamo.debeAbandonarse(AHORA.plusSeconds(30 * 60 - 1))).isFalse();
    assertThat(reclamo.debeAbandonarse(AHORA.plusSeconds(30 * 60))).isTrue();
  }

  @Test
  void debeAbandonarse_porRevisar_nunca() {
    Reclamo reclamo = conDatos();
    reclamo.confirmar(AHORA);

    assertThat(reclamo.debeAbandonarse(AHORA.plusSeconds(24 * 3600))).isFalse();
  }

  // --- Convertir y descartar (CU-23 pasos 11 y 11a) ---

  @Test
  void convertir_porRevisar_quedaEnlazadoAlIncidente() {
    Reclamo reclamo = porRevisar();

    reclamo.convertir(INCIDENTE, OPERADOR, AHORA);

    assertThat(reclamo.getEstado()).isEqualTo(EstadoReclamo.CONVERTIDO);
    assertThat(reclamo.getIdIncidente()).isEqualTo(INCIDENTE);
    assertThat(reclamo.getIdUsuarioDecision()).isEqualTo(OPERADOR);
    assertThat(reclamo.getDecididoEn()).isEqualTo(AHORA);
  }

  @Test
  void descartar_conMotivo_quedaDescartado() {
    Reclamo reclamo = porRevisar();

    reclamo.descartar(MotivoDescarte.BROMA, "  ", OPERADOR, AHORA);

    assertThat(reclamo.getEstado()).isEqualTo(EstadoReclamo.DESCARTADO);
    assertThat(reclamo.getMotivoDescarte()).isEqualTo(MotivoDescarte.BROMA);
    assertThat(reclamo.getDetalleDescarte()).isNull();
    assertThat(reclamo.getIdUsuarioDecision()).isEqualTo(OPERADOR);
  }

  @Test
  void descartar_otroSinDetalle_rechaza() {
    Reclamo reclamo = porRevisar();

    assertThatThrownBy(() -> reclamo.descartar(MotivoDescarte.OTRO, null, OPERADOR, AHORA))
        .isInstanceOf(ReglaNegocioException.class);
    assertThat(reclamo.getEstado()).isEqualTo(EstadoReclamo.POR_REVISAR);
  }

  @Test
  void descartar_otroConDetalle_loGuardaSinEspacios() {
    Reclamo reclamo = porRevisar();

    reclamo.descartar(MotivoDescarte.OTRO, "  Ya reparado  ", OPERADOR, AHORA);

    assertThat(reclamo.getDetalleDescarte()).isEqualTo("Ya reparado");
  }

  // --- Conversación (#184) ---

  private static final BigDecimal LATITUD = new BigDecimal("-34.900000");
  private static final BigDecimal LONGITUD = new BigDecimal("-56.160000");

  @Test
  void iniciar_empiezaPreguntandoDonde() {
    assertThat(nuevo().getPaso()).isEqualTo(PasoConversacion.DONDE);
  }

  @Test
  void avanzar_vaAlPrimerDatoQueFalta() {
    Reclamo reclamo = nuevo();

    reclamo.avanzar(0);
    assertThat(reclamo.getPaso()).isEqualTo(PasoConversacion.DONDE);

    reclamo.indicarInstalacion(10L);
    reclamo.avanzar(0);
    assertThat(reclamo.getPaso()).isEqualTo(PasoConversacion.QUE_PASO);

    reclamo.indicarDescripcion("Está apagado");
    reclamo.avanzar(0);
    assertThat(reclamo.getPaso()).isEqualTo(PasoConversacion.FOTO);

    reclamo.cerrarFotos();
    reclamo.avanzar(0);
    assertThat(reclamo.getPaso()).isEqualTo(PasoConversacion.RESUMEN);
  }

  @Test
  void avanzar_conTodosLosDatos_salteaLosPasosCumplidos() {
    Reclamo reclamo = nuevo();
    reclamo.indicarDescripcion("Está apagado");
    reclamo.indicarUbicacion(LATITUD, LONGITUD);

    reclamo.avanzar(2);
    assertThat(reclamo.getPaso()).isEqualTo(PasoConversacion.FOTO);

    reclamo.avanzar(FotoReclamo.MAXIMO_POR_RECLAMO);
    assertThat(reclamo.getPaso()).isEqualTo(PasoConversacion.RESUMEN);
  }

  @ParameterizedTest
  @EnumSource(DatoReclamo.class)
  void corregir_preguntaSoloEseDatoYVuelveAlResumen(DatoReclamo dato) {
    Reclamo reclamo = enResumen();

    reclamo.corregir(dato);
    reclamo.avanzar(0);

    switch (dato) {
      case DONDE -> {
        assertThat(reclamo.getPaso()).isEqualTo(PasoConversacion.DONDE);
        assertThat(reclamo.tieneLugar()).isFalse();
        assertThat(reclamo.getDescripcion()).isEqualTo("Está apagado");
        reclamo.indicarDireccion("Av. Italia y Comercio");
      }
      case QUE_PASO -> {
        assertThat(reclamo.getPaso()).isEqualTo(PasoConversacion.QUE_PASO);
        assertThat(reclamo.getIdInstalacion()).isEqualTo(10L);
        reclamo.indicarDescripcion("La roja no prende");
      }
      case FOTOS -> {
        assertThat(reclamo.getPaso()).isEqualTo(PasoConversacion.FOTO);
        reclamo.cerrarFotos();
      }
    }
    reclamo.avanzar(0);
    assertThat(reclamo.getPaso()).isEqualTo(PasoConversacion.RESUMEN);
  }

  @Test
  void indicarInstalacion_reemplazaLaDireccionYConservaLaUbicacion() {
    Reclamo reclamo = nuevo();
    reclamo.indicarUbicacion(LATITUD, LONGITUD);
    reclamo.indicarDireccion("Av. Italia y Comercio");

    reclamo.indicarInstalacion(10L);

    assertThat(reclamo.getDireccion()).isNull();
    assertThat(reclamo.getLatitud()).isEqualTo(LATITUD);
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "  ?  ", "no", "12345"})
  void indicarDireccion_queNoAlcanza_rechaza(String texto) {
    assertThatThrownBy(() -> nuevo().indicarDireccion(texto))
        .isInstanceOf(ReglaNegocioException.class);
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "??", "ok", "123456", "\uD83D\uDC4D"})
  void indicarDescripcion_queNoAlcanza_rechaza(String texto) {
    assertThatThrownBy(() -> nuevo().indicarDescripcion(texto))
        .isInstanceOf(ReglaNegocioException.class);
  }

  @Test
  void indicarDescripcion_larga_seCortaSinPartirUnEmoji() {
    Reclamo reclamo = nuevo();

    reclamo.indicarDescripcion("a".repeat(Reclamo.LARGO_DESCRIPCION - 1) + "\uD83D\uDC4D");

    assertThat(reclamo.getDescripcion()).isEqualTo("a".repeat(Reclamo.LARGO_DESCRIPCION - 1));
  }

  // --- Botones: valen solo los de la última pregunta ---

  static Stream<Consumer<Reclamo>> cambiosEnElResumen() {
    return Stream.of(
        Reclamo::registrarFoto,
        r -> r.indicarUbicacion(LATITUD, LONGITUD),
        r -> r.indicarInstalacion(11L),
        r -> r.indicarDescripcion("Otra cosa"));
  }

  @ParameterizedTest
  @MethodSource("cambiosEnElResumen")
  void boton_delResumenAnterior_dejaDeValerSiCambiaUnDato(Consumer<Reclamo> cambio) {
    Reclamo reclamo = enResumen();
    EleccionBoton anterior = EleccionBoton.de(reclamo, AccionBoton.ENVIAR);
    assertThat(anterior.vigenteEn(reclamo)).isTrue();

    cambio.accept(reclamo);
    reclamo.avanzar(1);

    assertThat(reclamo.getPaso()).isEqualTo(PasoConversacion.RESUMEN);
    assertThat(anterior.vigenteEn(reclamo)).isFalse();
    assertThat(EleccionBoton.de(reclamo, AccionBoton.ENVIAR).vigenteEn(reclamo)).isTrue();
  }

  @Test
  void boton_deOtroPasoReclamoOEstado_noVale() {
    Reclamo reclamo = enResumen();
    EleccionBoton enviar = EleccionBoton.de(reclamo, AccionBoton.ENVIAR);

    assertThat(EleccionBoton.de(reclamo, AccionBoton.LISTO).vigenteEn(reclamo)).isFalse();
    assertThat(
            new EleccionBoton(99L, reclamo.getTurno(), AccionBoton.ENVIAR, null).vigenteEn(reclamo))
        .isFalse();
    reclamo.confirmar(AHORA);
    assertThat(enviar.vigenteEn(reclamo)).isFalse();
  }

  private static Reclamo nuevo() {
    Reclamo reclamo = Reclamo.iniciar(CanalReclamo.TELEGRAM, "12345", AHORA);
    ReflectionTestUtils.setField(reclamo, "id", 5L);
    return reclamo;
  }

  private static Reclamo enResumen() {
    Reclamo reclamo = nuevo();
    reclamo.indicarInstalacion(10L);
    reclamo.indicarDescripcion("Está apagado");
    reclamo.cerrarFotos();
    reclamo.avanzar(0);
    return reclamo;
  }

  // --- Transiciones inválidas: cada estado admite solo las suyas ---

  static Stream<Arguments> transicionesInvalidas() {
    Consumer<Reclamo> confirmar = r -> r.confirmar(AHORA);
    Consumer<Reclamo> escribir = r -> r.registrarMensaje(AHORA);
    Consumer<Reclamo> describir = r -> r.indicarDescripcion("Está apagado");
    Consumer<Reclamo> abandonar = r -> r.abandonar(AHORA);
    Consumer<Reclamo> convertir = r -> r.convertir(INCIDENTE, OPERADOR, AHORA);
    Consumer<Reclamo> descartar = r -> r.descartar(MotivoDescarte.BROMA, null, OPERADOR, AHORA);
    return Stream.of(
        Arguments.of(EstadoReclamo.POR_REVISAR, "cargar datos", escribir),
        Arguments.of(EstadoReclamo.POR_REVISAR, "cargar datos", describir),
        Arguments.of(EstadoReclamo.ABANDONADO, "cargar datos", describir),
        Arguments.of(EstadoReclamo.EN_CONVERSACION, "convertir", convertir),
        Arguments.of(EstadoReclamo.EN_CONVERSACION, "descartar", descartar),
        Arguments.of(EstadoReclamo.POR_REVISAR, "confirmar", confirmar),
        Arguments.of(EstadoReclamo.POR_REVISAR, "abandonar", abandonar),
        Arguments.of(EstadoReclamo.CONVERTIDO, "descartar", descartar),
        Arguments.of(EstadoReclamo.DESCARTADO, "convertir", convertir),
        Arguments.of(EstadoReclamo.ABANDONADO, "confirmar", confirmar));
  }

  @ParameterizedTest(name = "{0} no admite {1}")
  @MethodSource("transicionesInvalidas")
  void transicionInvalida_lanzaConElEstadoActual(
      EstadoReclamo estado, String operacion, Consumer<Reclamo> accion) {
    Reclamo reclamo = conDatos();
    ReflectionTestUtils.setField(reclamo, "estado", estado);

    assertThatThrownBy(() -> accion.accept(reclamo))
        .isInstanceOf(TransicionReclamoInvalidaException.class)
        .hasMessageContaining(operacion)
        .extracting(e -> ((TransicionReclamoInvalidaException) e).getPropiedades())
        .isEqualTo(java.util.Map.of("estadoActual", estado));
    assertThat(reclamo.getEstado()).isEqualTo(estado);
  }

  // --- Auxiliares: los datos los carga la conversación (#184); acá se ponen directo ---

  private static Reclamo conDatos() {
    Reclamo reclamo = Reclamo.iniciar(CanalReclamo.TELEGRAM, "12345", AHORA);
    ReflectionTestUtils.setField(reclamo, "idInstalacion", 10L);
    ReflectionTestUtils.setField(reclamo, "latitud", new BigDecimal("-34.900000"));
    ReflectionTestUtils.setField(reclamo, "longitud", new BigDecimal("-56.160000"));
    ReflectionTestUtils.setField(reclamo, "descripcion", "La roja no prende");
    return reclamo;
  }

  private static Reclamo porRevisar() {
    Reclamo reclamo = conDatos();
    reclamo.confirmar(AHORA);
    return reclamo;
  }
}
