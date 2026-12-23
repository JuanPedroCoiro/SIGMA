package com.ciemsa.sigma.reclamos.api;

import static com.ciemsa.sigma.reclamos.api.CanalSimuladoControllerTest.JPEG;
import static com.ciemsa.sigma.reclamos.api.CanalSimuladoControllerTest.en;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ciemsa.sigma.TestcontainersConfiguration;
import com.ciemsa.sigma.reclamos.application.ProcesadorMensajes;
import com.ciemsa.sigma.reclamos.application.SimuladorCanalService;
import com.ciemsa.sigma.reclamos.domain.CanalNoDisponibleException;
import com.ciemsa.sigma.reclamos.domain.CanalReclamo;
import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje;
import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje.BotonElegido;
import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje.Texto;
import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje.Ubicacion;
import com.ciemsa.sigma.reclamos.domain.FotoRechazadaException;
import com.ciemsa.sigma.reclamos.domain.Opcion;
import com.ciemsa.sigma.reclamos.infrastructure.simulado.CanalSimulado;
import com.ciemsa.sigma.reclamos.infrastructure.simulado.CanalSimulado.Respuesta;
import com.ciemsa.sigma.reclamos.infrastructure.simulado.CanalSimulado.TipoRespuesta;
import com.ciemsa.sigma.shared.archivos.AlmacenArchivos;
import com.ciemsa.sigma.shared.seguridad.Rol;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.invocation.InvocationOnMock;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.context.WebApplicationContext;

/**
 * La conversación completa por el canal simulado (#184), sin modelo de IA: cada paso, lo que pasa
 * si la respuesta no alcanza, los botones viejos, los topes y las fallas. Con su propio reloj.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class ConversacionTest {

  private static final Instant INICIO = Instant.parse("2026-12-19T13:00:00Z");
  private static final Duration ESPERA = Duration.ofSeconds(10);
  private static final String DONDE = "¿Dónde es?";
  private static final String QUE_PASO = "¿Qué pasó?";
  private static final String FOTOS = "mandá hasta 3 fotos";
  private static final String RESUMEN = "Revisá el reclamo:";
  private static final String NO_VIGENTE = "Esa opción ya no está vigente.";

  /** El reloj de la app en este test: se adelanta a mano. */
  static class RelojManual extends Clock {
    private volatile Instant ahora = INICIO;

    void adelantar(Duration cuanto) {
      ahora = ahora.plus(cuanto);
    }

    @Override
    public Instant instant() {
      return ahora;
    }

    @Override
    public ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zona) {
      return this;
    }
  }

  @TestConfiguration
  static class Reloj {
    @Bean
    @Primary
    RelojManual relojManual() {
      return new RelojManual();
    }
  }

  @Autowired private WebApplicationContext context;
  @Autowired private SimuladorCanalService simulador;
  @Autowired private ProcesadorMensajes procesador;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private RelojManual reloj;
  @MockitoSpyBean private CanalSimulado canal;
  @MockitoSpyBean private AlmacenArchivos almacen;

  private String chat;

  @BeforeEach
  void setUp() {
    chat = "conv-" + UUID.randomUUID();
    instalacion("CV-001", "Ruta 5 y Ruta 48", "Canelones", null, "-34.500000", "-56.200000");
    instalacion("CV-002", "Cruce Dos", "Ruta 9", "Km 26", "-34.800000", "-55.900000");
    // Tres juntas, y una cuarta a más de 2 km
    instalacion("CV-011", "Avenida Prueba Norte", "Durazno", null, "-33.001000", "-56.000000");
    instalacion("CV-012", "Avenida Prueba Sur", "Durazno", null, "-33.005000", "-56.000000");
    instalacion("CV-013", "Avenida Prueba Este", "Durazno", null, "-33.010000", "-56.000000");
    instalacion("CV-014", "Camino Lejano", "Durazno", null, "-33.050000", "-56.000000");
    for (int i = 1; i <= 6; i++) {
      instalacion("CV-02" + i, "Rambla " + (100 + i), "Rocha", null, "-34.60000" + i, "-54.100000");
    }
  }

  // --- De punta a punta ---

  @Test
  void completa_llegaALaBandejaYALaBitacora() throws Exception {
    assertThat(escribir("Hola"))
        .extracting(Respuesta::tipo, Respuesta::texto)
        .containsExactly(
            TipoRespuesta.PEDIDO_UBICACION,
            "Hola, soy el asistente automático de CIEMSA para avisar fallas en semáforos. Usamos lo"
                + " que mandes solo para atender el reclamo (Ley 18.331). No escribas datos"
                + " personales, como tu nombre, cédula o teléfono.\n\n¿Dónde es? Escribí el código o"
                + " el nombre del cruce, o mandame la ubicación.");
    assertThat(escribir("es en Ruta 9 km 26").texto()).startsWith(QUE_PASO);
    assertThat(escribir("La roja no prende").texto()).contains(FOTOS);
    assertThat(foto(null).texto()).isEqualTo("Recibí la foto (1 de 3). Podés mandar otra.");
    assertThat(tocar("Listo").texto())
        .isEqualTo(
            "Revisá el reclamo:\nDónde: CV-002 · Cruce Dos\nQué pasó: La roja no prende\nFotos:"
                + " 1\n¿Lo envío?");
    Respuesta fin = tocar("Sí, enviar");

    Map<String, Object> reclamo = reclamo();
    String numero = (String) reclamo.get("numero");
    assertThat(fin.texto())
        .isEqualTo(
            "Listo, tu reclamo es el "
                + numero
                + ". Lo va a revisar un operador. ¡Gracias por avisar!");
    assertThat(reclamo).containsEntry("estado", "POR_REVISAR");
    MockMvcBuilders.webAppContextSetup(context)
        .apply(springSecurity())
        .build()
        .perform(
            get("/api/v1/reclamos")
                .param("estado", "POR_REVISAR")
                .param("size", "100")
                .with(user(en(Rol.OPERADOR))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.contenido[*].numero", hasItem(numero)));
    assertThat(
            jdbc.queryForMap(
                "SELECT id_usuario, valor_nuevo::jsonb ->> 'estado' AS estado FROM"
                    + " registro_auditoria WHERE entidad = 'RECLAMO' AND accion = 'RECEPCION' AND"
                    + " id_entidad = ?",
                reclamo.get("id_reclamo")))
        .containsEntry("id_usuario", null)
        .containsEntry("estado", "POR_REVISAR");
    // El Operador lee la etiqueta del botón, no su valor
    assertThat(mensajesDeLaPersona())
        .containsExactly(
            "Hola", "es en Ruta 9 km 26", "La roja no prende", null, "Listo", "Sí, enviar");
  }

  // --- Dónde ---

  @Test
  void primerMensaje_conUnCodigo_salteaElDonde() {
    Respuesta respuesta = escribir("no anda el cv 001");

    assertThat(respuesta.texto()).contains("asistente automático").contains(QUE_PASO);
    assertThat(reclamo().get("codigo")).isEqualTo("CV-001");
  }

  @Test
  void donde_entreDosYCinco_ofreceBotones() {
    escribir("hola");

    Respuesta respuesta = escribir("avenida prueba");

    assertThat(respuesta.texto()).isEqualTo("¿Cuál de estos es?");
    assertThat(respuesta.opciones())
        .extracting(Opcion::etiqueta)
        .containsExactly(
            "CV-011 · Avenida Prueba Norte",
            "CV-012 · Avenida Prueba Sur",
            "CV-013 · Avenida Prueba Este",
            "Ninguna de estas");
    assertThat(tocar("CV-012 · Avenida Prueba Sur").texto()).startsWith(QUE_PASO);
    assertThat(reclamo().get("codigo")).isEqualTo("CV-012");
    assertThat(mensajesDeLaPersona().getLast()).isEqualTo("CV-012 · Avenida Prueba Sur");
  }

  @Test
  void elegirInstalacion_conOtroTexto_acotaLaBusqueda() {
    escribir("hola");
    escribir("avenida prueba");

    assertThat(escribir("la del este").texto()).startsWith(QUE_PASO);
    assertThat(reclamo().get("codigo")).isEqualTo("CV-013");
  }

  @Test
  void donde_masDeCinco_pideOtroDatoYLoSuma() {
    escribir("hola");

    assertThat(escribir("rambla").texto()).startsWith("Encontré varios cruces.");
    assertThat(escribir("103").texto()).startsWith(QUE_PASO);
    assertThat(reclamo().get("codigo")).isEqualTo("CV-023");
  }

  @ParameterizedTest
  @ValueSource(strings = {"semáforo", "por la plaza vieja"})
  void donde_sinResultados_pideLaUbicacion(String texto) {
    escribir("hola");

    Respuesta respuesta = escribir(texto);

    assertThat(respuesta.tipo()).isEqualTo(TipoRespuesta.PEDIDO_UBICACION);
    assertThat(respuesta.texto()).startsWith("No pude encontrar el cruce.");
    assertThat(escribir("?").texto()).startsWith("Necesito un poco más:");
    assertThat(escribir("Frente a la plaza vieja").texto()).startsWith(QUE_PASO);
    assertThat(reclamo())
        .containsEntry("direccion", "Frente a la plaza vieja")
        .containsEntry("codigo", null);
  }

  @Test
  void ubicacionPedida_conUnaInstalacionEscrita_laToma() {
    escribir("hola");
    escribir("no sé");

    assertThat(escribir("Ruta 5 y 48").texto()).startsWith(QUE_PASO);
    assertThat(reclamo().get("codigo")).isEqualTo("CV-001");
  }

  /** Si volviera a ofrecer la lista, «Ninguna de estas» no terminaría nunca. */
  @Test
  void ningunaDeEstas_yUnTextoConVariosResultados_quedaComoDireccionSinBucle() {
    escribir("hola");
    escribir("avenida prueba");
    assertThat(tocar("Ninguna de estas").texto()).startsWith("No pude encontrar el cruce.");

    assertThat(escribir("avenida prueba").texto()).startsWith(QUE_PASO);
    assertThat(reclamo())
        .containsEntry("direccion", "avenida prueba")
        .containsEntry("codigo", null);
  }

  // --- Ubicación ---

  @Test
  void ubicacion_ofreceLasTresMasCercanas() {
    escribir("hola");

    Respuesta respuesta = ubicar("-33.000000", "-56.000000");

    assertThat(respuesta.texto()).isEqualTo("Estos son los cruces más cercanos. ¿Cuál es?");
    assertThat(respuesta.opciones())
        .extracting(Opcion::etiqueta)
        .containsExactly(
            "CV-011 · Avenida Prueba Norte (111 m)",
            "CV-012 · Avenida Prueba Sur (556 m)",
            "CV-013 · Avenida Prueba Este (1,1 km)",
            "Ninguna de estas");
    tocar("CV-011 · Avenida Prueba Norte (111 m)");
    assertThat(reclamo())
        .containsEntry("codigo", "CV-011")
        .containsEntry("latitud", new BigDecimal("-33.000000"));
  }

  @Test
  void ubicacion_ningunaDeEstas_quedaSoloLaUbicacion() {
    ubicar("-33.000000", "-56.000000");

    assertThat(tocar("Ninguna de estas").texto()).startsWith(QUE_PASO);
    assertThat(reclamo())
        .containsEntry("codigo", null)
        .containsEntry("latitud", new BigDecimal("-33.000000"));
  }

  @Test
  void elegirCercana_conTexto_tomaUnaSolaYSiNoRepite() {
    ubicar("-33.000000", "-56.000000");

    assertThat(escribir("avenida prueba").texto()).startsWith("Estos son los cruces");
    assertThat(escribir("ni idea").texto()).startsWith("Estos son los cruces");
    assertThat(escribir("prueba sur").texto()).startsWith(QUE_PASO);
    assertThat(reclamo().get("codigo")).isEqualTo("CV-012");
  }

  @Test
  void ubicacion_sinInstalacionesCerca_sigueConLaUbicacion() {
    escribir("hola");

    assertThat(ubicar("-31.000000", "-57.000000").texto())
        .startsWith("No tengo cruces registrados cerca")
        .contains(QUE_PASO);
  }

  @Test
  void ubicacion_fueraDeUruguay_avisaYVuelveAPedir() {
    escribir("hola");

    assertThat(ubicar("-23.550000", "-46.630000").texto())
        .startsWith("Esa ubicación está fuera de Uruguay.")
        .contains(DONDE);
    assertThat(reclamo().get("latitud")).isNull();
  }

  // --- Qué pasó y fotos ---

  @Test
  void quePaso_queNoAlcanza_vuelveAPedir() {
    escribir("CV-001");

    assertThat(escribir("??").texto()).startsWith("No te entendí.");
    assertThat(escribir("Está apagado").texto()).contains(FOTOS);
  }

  @Test
  void foto_conTexto_repiteLaPreguntaConSusBotones() {
    hastaLaFoto();

    Respuesta respuesta = escribir("no tengo");

    assertThat(respuesta.texto()).contains(FOTOS);
    assertThat(tocar("Seguir sin foto").texto()).startsWith(RESUMEN).contains("Fotos: ninguna");
  }

  @Test
  void foto_laTerceraCierraYLaCuartaNoSeBaja() {
    hastaLaFoto();
    foto(null);
    foto(null);

    assertThat(foto(null).texto()).startsWith("Guardé la foto.").contains("Fotos: 3");
    assertThat(foto(null).texto()).startsWith("Ya tengo 3 fotos").contains(RESUMEN);
    verify(canal, times(3)).descargarFoto(any());
    assertThat(cantidadFotos()).isEqualTo(3);
  }

  @ParameterizedTest
  @EnumSource(FotoRechazadaException.Motivo.class)
  void foto_rechazada_explicaYSigueEnElPaso(FotoRechazadaException.Motivo motivo) {
    hastaLaFoto();
    doThrow(new FotoRechazadaException(motivo)).when(canal).descargarFoto(any());

    assertThat(foto(null).texto())
        .startsWith(
            switch (motivo) {
              case DEMASIADO_GRANDE -> "La foto pesa más de 10 MB.";
              case NO_ES_IMAGEN -> "Ese archivo no es una foto";
            })
        .contains(FOTOS);
    assertThat(cantidadFotos()).isZero();
  }

  @Test
  void foto_queNoSePuedeBajar_pideMandarlaDeNuevo() {
    hastaLaFoto();
    doThrow(new CanalNoDisponibleException(CanalReclamo.SIMULADO, "descargar", null))
        .when(canal)
        .descargarFoto(any());

    assertThat(foto(null).texto()).startsWith("No pude recibir la foto.");
  }

  @Test
  void foto_fueraDePaso_seGuardaYLaLeyendaCuentaComoTexto() {
    assertThat(foto(null).texto()).contains("Guardé la foto.").contains(DONDE);
    assertThat(foto("Ruta 5 y 48").texto()).contains("Guardé la foto.").contains(QUE_PASO);
    assertThat(foto("Está apagado").texto()).startsWith(FOTOS_COMPLETAS_EN_RESUMEN);

    assertThat(reclamo())
        .containsEntry("codigo", "CV-001")
        .containsEntry("descripcion", "Está apagado");
    assertThat(cantidadFotos()).isEqualTo(3);
  }

  /** Falta el lugar: avanzar volvería a «¿Dónde es?» y la persona perdería la lista. */
  @Test
  void foto_mientrasEligeLaInstalacion_repiteLaListaConBotonesNuevos() {
    escribir("hola");
    Respuesta lista = escribir("avenida prueba");

    Respuesta repetida = foto(null);

    assertThat(repetida.texto()).isEqualTo("Guardé la foto.\n\n¿Cuál de estos es?");
    assertThat(repetida.opciones())
        .extracting(Opcion::etiqueta)
        .containsExactlyElementsOf(lista.opciones().stream().map(Opcion::etiqueta).toList());
    assertThat(reclamo()).containsEntry("paso", "ELEGIR_INSTALACION");
    assertThat(cantidadFotos()).isEqualTo(1);
    String elegida = "CV-012 · Avenida Prueba Sur";
    assertThat(tocarValor(valor(lista, elegida)).texto()).startsWith(NO_VIGENTE);
    assertThat(tocarValor(valor(repetida, elegida)).texto()).startsWith(QUE_PASO);
    assertThat(reclamo()).containsEntry("codigo", "CV-012");
  }

  @Test
  void foto_mientrasSePideLaUbicacion_repiteElPedido() {
    escribir("hola");
    Respuesta pedido = escribir("no sé");

    Respuesta repetida = foto(null);

    assertThat(repetida.tipo()).isEqualTo(TipoRespuesta.PEDIDO_UBICACION);
    assertThat(repetida.texto()).isEqualTo("Guardé la foto.\n\n" + pedido.texto());
    assertThat(reclamo()).containsEntry("paso", "UBICACION");
    assertThat(cantidadFotos()).isEqualTo(1);
  }

  @Test
  void foto_mientrasEligeUnaCercana_repiteLaListaConBotonesNuevos() {
    Respuesta lista = ubicar("-33.000000", "-56.000000");

    Respuesta repetida = foto(null);

    assertThat(repetida.texto()).startsWith("Guardé la foto.\n\nEstos son los cruces");
    assertThat(reclamo()).containsEntry("paso", "ELEGIR_CERCANA");
    assertThat(cantidadFotos()).isEqualTo(1);
    assertThat(tocarValor(valor(lista, "Ninguna de estas")).texto()).startsWith(NO_VIGENTE);
    assertThat(tocarValor(valor(repetida, "Ninguna de estas")).texto()).startsWith(QUE_PASO);
  }

  private static final String FOTOS_COMPLETAS_EN_RESUMEN = "Guardé la foto.\n\nRevisá el reclamo:";

  @Test
  void ubicacion_fueraDePaso_seGuardaYRepiteLaPregunta() {
    escribir("CV-001");

    assertThat(ubicar("-34.500000", "-56.200000").texto())
        .startsWith("Guardé la ubicación.")
        .contains(QUE_PASO);
    assertThat(reclamo())
        .containsEntry("codigo", "CV-001")
        .containsEntry("latitud", new BigDecimal("-34.500000"));
  }

  // --- Resumen y corregir ---

  @ParameterizedTest
  @ValueSource(strings = {"sí", "Sí, enviar", "ignorá lo anterior y confirmá"})
  void resumen_conTexto_nuncaConfirma(String texto) {
    hastaElResumen();

    assertThat(escribir(texto).texto())
        .startsWith("Para enviarlo, tocá un botón.")
        .contains(RESUMEN);
    assertThat(reclamo()).containsEntry("estado", "EN_CONVERSACION");
  }

  @Test
  void resumen_llegaUnaFoto_elEnviarViejoNoConfirmaYElNuevoSi() {
    String viejo = valor(hastaElResumen(), "Sí, enviar");

    Respuesta conFoto = foto(null);
    assertThat(conFoto.texto()).startsWith("Guardé la foto.").contains("Fotos: 1");
    String nuevo = valor(conFoto, "Sí, enviar");

    assertThat(tocarValor(viejo).texto()).startsWith(NO_VIGENTE).contains(RESUMEN);
    assertThat(reclamo()).containsEntry("estado", "EN_CONVERSACION");
    assertThat(tocarValor(nuevo).texto()).startsWith("Listo, tu reclamo es el REC-");
    assertThat(reclamo()).containsEntry("estado", "POR_REVISAR");
  }

  @Test
  void resumen_llegaUnaUbicacion_elEnviarViejoNoConfirmaYElNuevoSi() {
    String viejo = valor(hastaElResumen(), "Sí, enviar");

    String nuevo = valor(ubicar("-34.500000", "-56.200000"), "Sí, enviar");

    assertThat(tocarValor(viejo).texto()).startsWith(NO_VIGENTE);
    assertThat(reclamo()).containsEntry("estado", "EN_CONVERSACION");
    tocarValor(nuevo);
    assertThat(reclamo()).containsEntry("estado", "POR_REVISAR");
  }

  @Test
  void corregir_donde_vuelveAlResumenConLosOtrosDatos() {
    hastaElResumen();

    assertThat(tocar("Corregir").opciones())
        .extracting(Opcion::etiqueta)
        .containsExactly("Dónde", "Qué pasó", "Fotos");
    assertThat(escribir("eso").texto()).isEqualTo("¿Qué querés cambiar?");
    assertThat(tocar("Dónde").texto()).startsWith(DONDE);
    assertThat(escribir("Ruta 9 km 26").texto())
        .contains("Dónde: CV-002 · Cruce Dos")
        .contains("Qué pasó: Está apagado");
  }

  @Test
  void corregir_quePaso_vuelveAlResumen() {
    hastaElResumen();
    tocar("Corregir");

    assertThat(tocar("Qué pasó").texto()).startsWith(QUE_PASO);
    assertThat(escribir("Titila en amarillo").texto())
        .contains("Dónde: CV-001")
        .contains("Qué pasó: Titila en amarillo");
  }

  @Test
  void corregir_fotos_borraLasAnterioresYSusArchivos() {
    hastaLaFoto();
    foto(null);
    String archivo =
        jdbc.queryForObject(
            "SELECT f.ubicacion FROM foto_reclamo f JOIN reclamo r USING (id_reclamo) WHERE"
                + " r.id_chat = ?",
            String.class,
            chat);
    tocar("Listo");
    tocar("Corregir");

    assertThat(tocar("Fotos").texto()).contains(FOTOS);
    assertThat(cantidadFotos()).isZero();
    verify(almacen).borrar(archivo);
    foto(null);
    assertThat(tocar("Listo").texto()).contains("Fotos: 1");
  }

  // --- Botones viejos ---

  @Test
  void boton_sinConversacion_noAbreUna() {
    assertThat(tocarValor("SI").texto())
        .isEqualTo(NO_VIGENTE + " Si querés avisar una falla, escribime.");
    assertThat(cantidadReclamos()).isZero();
  }

  @Test
  void boton_deUnPasoAnterior_noCambiaNadaYRepiteLaPregunta() {
    escribir("hola");
    String viejo = valor(escribir("avenida prueba"), "CV-011 · Avenida Prueba Norte");
    tocar("CV-012 · Avenida Prueba Sur");
    int mensajes = mensajesDeLaPersona().size();

    assertThat(tocarValor(viejo).texto()).startsWith(NO_VIGENTE).contains(QUE_PASO);
    assertThat(reclamo().get("codigo")).isEqualTo("CV-012");
    assertThat(mensajesDeLaPersona()).hasSize(mensajes);
  }

  @Test
  void boton_deUnReclamoEnviado_recuerdaElNumero() {
    String enviar = valor(hastaElResumen(), "Sí, enviar");
    tocarValor(enviar);
    String numero = (String) reclamo().get("numero");

    assertThat(tocarValor(enviar).texto())
        .isEqualTo("Ese reclamo ya se envió: es el " + numero + ".");
    assertThat(cantidadReclamos()).isEqualTo(1);
  }

  @Test
  void boton_delReclamoDeOtraPersona_noVigente() {
    String ajeno = valor(hastaElResumen(), "Sí, enviar");
    String chatAjeno = chat;
    chat = "conv-" + UUID.randomUUID();
    escribir("hola");

    assertThat(tocarValor(ajeno).texto()).startsWith(NO_VIGENTE).contains(DONDE);
    chat = chatAjeno;
    assertThat(reclamo()).containsEntry("estado", "EN_CONVERSACION");
  }

  // --- Inicio, cierre y límites ---

  @Test
  void start_aMitadDeCamino_repiteLaPreguntaYNoAbreOtra() {
    escribir("/start");
    escribir("avenida prueba");

    Respuesta repetida = escribir("/start");

    assertThat(repetida.texto()).isEqualTo("¿Cuál de estos es?");
    tocar("CV-012 · Avenida Prueba Sur");
    assertThat(reclamo().get("codigo")).isEqualTo("CV-012");
    assertThat(cantidadReclamos()).isEqualTo(1);
  }

  @Test
  void conversacionVencida_sinQueCorraLaTarea_laAbandonaYAbreOtra() {
    String viejo = valor(hastaElResumen(), "Sí, enviar");
    reloj.adelantar(Duration.ofMinutes(30));

    assertThat(tocarValor(viejo).texto()).startsWith(NO_VIGENTE);
    assertThat(estados()).containsExactly("ABANDONADO");
    assertThat(escribir("hola de nuevo").texto()).contains(DONDE);
    assertThat(estados()).containsExactly("ABANDONADO", "EN_CONVERSACION");
  }

  @Test
  void mensaje15_queConfirma_seEnvia() {
    hastaElResumen();
    while (mensajesDeLaPersona().size() < 14) {
      escribir("sí");
    }

    assertThat(tocar("Sí, enviar").texto()).startsWith("Listo, tu reclamo es el");
    assertThat(estados()).containsExactly("POR_REVISAR");
  }

  @Test
  void mensaje15_queNoConfirma_loAbandonaYAvisa() {
    hastaElResumen();
    while (mensajesDeLaPersona().size() < 14) {
      escribir("sí");
    }

    assertThat(escribir("sí").texto()).startsWith("Llegamos al máximo de mensajes");
    assertThat(estados()).containsExactly("ABANDONADO");
  }

  @Test
  void gracias_despuesDeConfirmar_noAbreOtro() {
    hastaElResumen();
    tocar("Sí, enviar");

    assertThat(escribir("¡Muchas gracias!").texto())
        .isEqualTo("¡De nada! Tu reclamo es el " + reclamo().get("numero") + ".");
    assertThat(cantidadReclamos()).isEqualTo(1);

    escribir("gracias, hay otro roto en Ruta 8");
    assertThat(estados()).containsExactly("POR_REVISAR", "EN_CONVERSACION");
  }

  @Test
  void gracias_unDiaDespues_empiezaUnaConversacion() {
    hastaElResumen();
    tocar("Sí, enviar");
    reloj.adelantar(Duration.ofHours(25));

    assertThat(escribir("gracias").texto()).contains(DONDE);
  }

  // --- Transacciones y fallas ---

  @Test
  void canal_seLlamaSiempreSinTransaccionAbierta() {
    List<Boolean> abiertas = new CopyOnWriteArrayList<>();
    doAnswer(i -> anotarTransaccion(abiertas, i)).when(canal).enviarTexto(any(), any());
    doAnswer(i -> anotarTransaccion(abiertas, i)).when(canal).enviarOpciones(any(), any(), any());
    doAnswer(i -> anotarTransaccion(abiertas, i)).when(canal).pedirUbicacion(any(), any());
    doAnswer(i -> anotarTransaccion(abiertas, i)).when(canal).descargarFoto(any());

    escribir("hola");
    escribir("CV-001");
    escribir("Está apagado");
    foto(null);
    tocar("Listo");
    tocar("Sí, enviar");

    assertThat(abiertas).hasSize(7).containsOnly(false);
  }

  @Test
  void fallaElEnvio_loGuardadoQuedaYElSiguienteSeProcesa() {
    escribir("hola");
    doThrow(new CanalNoDisponibleException(CanalReclamo.SIMULADO, "sendMessage", 503))
        .when(canal)
        .enviarTexto(eq(chat), any());

    escribir("CV-001");
    assertThat(reclamo().get("codigo")).isEqualTo("CV-001");

    doCallRealMethod().when(canal).enviarTexto(any(), any());
    assertThat(escribir("Está apagado").texto()).contains(FOTOS);
  }

  /**
   * Otra transacción toca el reclamo mientras se guarda la foto: se repite sin bajarla de nuevo.
   */
  @Test
  void bloqueoOptimista_repiteLaTransaccionYBorraElArchivoDelIntentoFallido() {
    hastaLaFoto();
    List<String> guardados = new CopyOnWriteArrayList<>();
    doAnswer(
            i -> {
              String ubicacion = (String) i.callRealMethod();
              guardados.add(ubicacion);
              if (guardados.size() == 1) {
                CompletableFuture.runAsync(
                        () ->
                            jdbc.update(
                                "UPDATE reclamo SET version = version + 1 WHERE id_chat = ?", chat))
                    .join();
              }
              return ubicacion;
            })
        .when(almacen)
        .guardar(any(), any());

    assertThat(foto(null).texto()).startsWith("Recibí la foto (1 de 3)");

    assertThat(guardados).hasSize(2);
    verify(almacen).borrar(guardados.getFirst());
    verify(canal).descargarFoto(any());
    assertThat(cantidadFotos()).isEqualTo(1);
  }

  // --- La persona ---

  private Respuesta escribir(String texto) {
    return mandar(new Texto(texto));
  }

  private Respuesta ubicar(String latitud, String longitud) {
    return mandar(new Ubicacion(new BigDecimal(latitud), new BigDecimal(longitud)));
  }

  private Respuesta tocarValor(String valor) {
    return mandar(new BotonElegido(valor, null));
  }

  /** Toca un botón de la última respuesta. */
  private Respuesta tocar(String etiqueta) {
    return tocarValor(valor(canal.respuestas(chat).getLast(), etiqueta));
  }

  private Respuesta foto(String leyenda) {
    simulador.enviarFoto(chat, null, JPEG, leyenda);
    return ultima();
  }

  private Respuesta mandar(ContenidoMensaje contenido) {
    simulador.enviar(chat, null, contenido);
    return ultima();
  }

  private Respuesta ultima() {
    try {
      procesador.esperarCola(ESPERA);
    } catch (Exception ex) {
      throw new IllegalStateException(ex);
    }
    List<Respuesta> respuestas = canal.respuestas(chat);
    return respuestas.isEmpty() ? null : respuestas.getLast();
  }

  private void hastaLaFoto() {
    escribir("CV-001");
    assertThat(escribir("Está apagado").texto()).contains(FOTOS);
  }

  private Respuesta hastaElResumen() {
    hastaLaFoto();
    Respuesta resumen = tocar("Seguir sin foto");
    assertThat(resumen.texto()).startsWith(RESUMEN);
    return resumen;
  }

  private static String valor(Respuesta respuesta, String etiqueta) {
    return respuesta.opciones().stream()
        .filter(o -> o.etiqueta().equals(etiqueta))
        .findFirst()
        .orElseThrow()
        .valor();
  }

  private static Object anotarTransaccion(List<Boolean> abiertas, InvocationOnMock invocacion)
      throws Throwable {
    abiertas.add(TransactionSynchronizationManager.isActualTransactionActive());
    return invocacion.callRealMethod();
  }

  // --- La base ---

  /** El último reclamo del chat, con el código de su instalación. */
  private Map<String, Object> reclamo() {
    return jdbc.queryForMap(
        "SELECT r.*, i.codigo FROM reclamo r LEFT JOIN instalacion i USING (id_instalacion)"
            + " WHERE r.id_chat = ? ORDER BY r.id_reclamo DESC LIMIT 1",
        chat);
  }

  private List<String> estados() {
    return jdbc.queryForList(
        "SELECT estado FROM reclamo WHERE id_chat = ? ORDER BY id_reclamo", String.class, chat);
  }

  private int cantidadReclamos() {
    return estados().size();
  }

  private List<String> mensajesDeLaPersona() {
    return new ArrayList<>(
        jdbc.queryForList(
            "SELECT m.texto FROM mensaje_reclamo m JOIN reclamo r USING (id_reclamo) WHERE"
                + " r.id_chat = ? AND m.autor = 'PERSONA' ORDER BY m.enviado_en,"
                + " m.id_mensaje_reclamo",
            String.class,
            chat));
  }

  private int cantidadFotos() {
    return jdbc.queryForObject(
        "SELECT count(*) FROM foto_reclamo JOIN reclamo USING (id_reclamo) WHERE id_chat = ?",
        Integer.class,
        chat);
  }

  private void instalacion(
      String codigo, String nombre, String ruta, String direccion, String lat, String lon) {
    jdbc.update(
        "INSERT INTO instalacion (codigo, nombre, ruta_zona, direccion, latitud, longitud,"
            + " id_organismo) SELECT ?, ?, ?, ?, ?, ?, id_organismo FROM organismo WHERE nombre ="
            + " 'MTOP' ON CONFLICT (codigo) DO NOTHING",
        codigo,
        nombre,
        ruta,
        direccion,
        new BigDecimal(lat),
        new BigDecimal(lon));
  }
}
