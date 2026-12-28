package com.ciemsa.sigma.reclamos.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ciemsa.sigma.activos.InstalacionService;
import com.ciemsa.sigma.activos.dto.InstalacionCandidata;
import com.ciemsa.sigma.ot.application.CategoriaFallaService;
import com.ciemsa.sigma.ot.domain.CategoriaFalla;
import com.ciemsa.sigma.reclamos.domain.CanalReclamo;
import com.ciemsa.sigma.reclamos.domain.ConsultaPropuesta;
import com.ciemsa.sigma.reclamos.domain.ConsultaPropuesta.Candidata;
import com.ciemsa.sigma.reclamos.domain.ModeloIA;
import com.ciemsa.sigma.reclamos.domain.MotivoDescarte;
import com.ciemsa.sigma.reclamos.domain.Reclamo;
import com.ciemsa.sigma.reclamos.domain.RespuestaModelo;
import com.ciemsa.sigma.reclamos.infrastructure.ReclamoRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.stream.LongStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.json.JsonMapper;

/** Qué candidatas se mandan y qué se acepta de la respuesta (#185), con los servicios simulados. */
class PropuestaReclamoServiceTest {

  private static final Instant AHORA = Instant.parse("2026-12-27T13:00:00Z");
  private static final Long ID = 7L;
  private static final BigDecimal LATITUD = new BigDecimal("-34.769123");
  private static final BigDecimal LONGITUD = new BigDecimal("-55.760456");
  private static final InstalacionCandidata RUTA_9_KM_40 =
      new InstalacionCandidata(50L, "DEV-005", "Cruce Dev 05", "Ruta 9", "Km 40", null);

  private final ReclamoRepository reclamos = mock(ReclamoRepository.class);
  private final CategoriaFallaService categorias = mock(CategoriaFallaService.class);
  private final InstalacionService instalaciones = mock(InstalacionService.class);
  private final ModeloIA modelo = mock(ModeloIA.class);
  private final GastoModeloService gasto = mock(GastoModeloService.class);
  private final PropuestaReclamoService servicio =
      new PropuestaReclamoService(
          reclamos,
          categorias,
          instalaciones,
          ClienteModeloTest.cliente(modelo, gasto, Duration.ofSeconds(8)),
          new LectorRespuestaModelo(new JsonMapper()),
          Clock.fixed(AHORA, ZoneOffset.UTC),
          2000);

  @BeforeEach
  void setUp() {
    List<CategoriaFalla> activas =
        List.of(categoria(1L, "Semáforo apagado"), categoria(2L, "Otra"));
    when(categorias.listarActivas()).thenReturn(activas);
    when(gasto.quedaMargen()).thenReturn(true);
    responde("{\"categoria\":null,\"codigoInstalacion\":null}");
  }

  // --- Candidatas ---

  @Test
  void soloConDireccion_todasLasActivasConSuDireccion() {
    porRevisar(false, "Ruta 9 km 40", false);
    when(instalaciones.candidatasActivas()).thenReturn(List.of(RUTA_9_KM_40));

    servicio.proponer(ID);

    ConsultaPropuesta consulta = consulta();
    assertThat(consulta.direccion()).isEqualTo("Ruta 9 km 40");
    assertThat(consulta.categorias()).containsExactly("Semáforo apagado", "Otra");
    assertThat(consulta.instalaciones())
        .containsExactly(new Candidata("DEV-005", "Cruce Dev 05", "Ruta 9", "Km 40", null));
  }

  @ParameterizedTest
  @CsvSource({"100,100", "101,0"})
  void soloConDireccion_conMasDe100ActivasSoloLaCategoria(int activas, int enviadas) {
    porRevisar(false, "Ruta 9 km 40", false);
    List<InstalacionCandidata> red =
        LongStream.rangeClosed(1, activas)
            .mapToObj(
                i -> new InstalacionCandidata(i, "T-" + i, "Cruce " + i, "Ruta 9", null, null))
            .toList();
    when(instalaciones.candidatasActivas()).thenReturn(red);

    servicio.proponer(ID);

    assertThat(consulta().instalaciones()).hasSize(enviadas);
    assertThat(consulta().categorias()).isNotEmpty();
  }

  @Test
  void conUbicacionYDireccion_lasCercanasConSusMetros() {
    porRevisar(false, "cerca del arroyo", true);
    when(instalaciones.candidatasCercanas(LATITUD, LONGITUD, 2000, 10))
        .thenReturn(
            List.of(new InstalacionCandidata(50L, "DEV-005", "Cruce", "Ruta 9", "Km 40", 111L)));

    servicio.proponer(ID);

    assertThat(consulta().instalaciones())
        .containsExactly(new Candidata("DEV-005", "Cruce", "Ruta 9", "Km 40", 111L));
    verify(instalaciones, never()).candidatasActivas();
  }

  @Test
  void conUbicacionYSinCercanas_soloLaCategoria() {
    porRevisar(false, "cerca del arroyo", true);

    servicio.proponer(ID);

    assertThat(consulta().instalaciones()).isEmpty();
  }

  /** Con la ubicación sola: tocó «Ninguna de estas» o no había ninguna cerca. */
  @Test
  void soloConUbicacion_soloLaCategoria() {
    porRevisar(false, null, true);

    servicio.proponer(ID);

    assertThat(consulta().instalaciones()).isEmpty();
    assertThat(consulta().direccion()).isNull();
    verify(instalaciones, never()).candidatasCercanas(any(), any(), anyInt(), anyInt());
    verify(instalaciones, never()).candidatasActivas();
  }

  @Test
  void instalacionIndicada_soloLaCategoria() {
    porRevisar(true, null, false);
    responde("{\"categoria\":\"Semáforo apagado\",\"codigoInstalacion\":\"DEV-005\"}");

    servicio.proponer(ID);

    assertThat(consulta().instalaciones()).isEmpty();
    verify(reclamos).guardarPropuesta(ID, 1L, null, AHORA);
  }

  @Test
  void sinCategoriasNiCandidatas_noLlama() {
    porRevisar(true, null, false);
    when(categorias.listarActivas()).thenReturn(List.of());

    servicio.proponer(ID);

    verify(modelo, never()).proponer(any());
  }

  @Test
  void yaDecidido_noLlama() {
    Reclamo reclamo = porRevisar(true, null, false);
    reclamo.descartar(MotivoDescarte.BROMA, null, 1L, AHORA);

    servicio.proponer(ID);

    verify(modelo, never()).proponer(any());
  }

  // --- Qué se manda ---

  @Test
  void datosPersonales_vanTapadosEnLosDosTextos() {
    Reclamo reclamo = nuevo();
    reclamo.indicarDireccion("frente a lo de ana@example.com");
    reclamo.indicarDescripcion("Está apagado, llamame al 099 123 456, CI 1.234.567-8");
    confirmar(reclamo);

    servicio.proponer(ID);

    assertThat(consulta().direccion()).isEqualTo("frente a lo de [correo]");
    assertThat(consulta().descripcion())
        .isEqualTo("Está apagado, llamame al [teléfono], CI [cédula]");
    assertThat(consulta().toString()).doesNotContain("apagado").doesNotContain("frente");
  }

  // --- Qué se acepta ---

  /** Los ids salen de lo que se mandó; un valor que no estaba se descarta sin perder el otro. */
  @ParameterizedTest
  @CsvSource(
      nullValues = "-",
      delimiter = '|',
      value = {
        "Semáforo apagado|DEV-005|1|50",
        "SEMÁFORO APAGADO|dev-005|1|50",
        "Semáforo apagado|-|1|-",
        "-|DEV-005|-|50",
        "Semáforo inventado|DEV-005|-|50",
        "Semáforo apagado|DEV-999|1|-",
        "Semáforo apagado|50|1|-"
      })
  void respuesta_soloLoQueEstabaEnLoEnviado(
      String categoria, String codigo, Long idCategoria, Long idInstalacion) {
    porRevisar(false, "Ruta 9 km 40", false);
    when(instalaciones.candidatasActivas()).thenReturn(List.of(RUTA_9_KM_40));
    responde(
        "{\"categoria\":%s,\"codigoInstalacion\":%s}"
            .formatted(
                categoria == null ? null : "\"" + categoria + "\"",
                codigo == null ? null : "\"" + codigo + "\""));

    servicio.proponer(ID);

    verify(reclamos).guardarPropuesta(ID, idCategoria, idInstalacion, AHORA);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "{\"categoria\":null,\"codigoInstalacion\":null}",
        "{\"categoria\":\"Inventada\",\"codigoInstalacion\":\"DEV-999\"}",
        "{\"categoria\":\"Otra\",\"aplicar\":true}",
        "{\"categoria\":1}",
        "Semáforo apagado"
      })
  void nadaQueGuardar_noSeGuarda(String respuesta) {
    porRevisar(true, null, false);
    responde(respuesta);

    servicio.proponer(ID);

    verify(modelo).proponer(any());
    verify(reclamos, never()).guardarPropuesta(any(), any(), any(), any());
  }

  // --- Ayudas ---

  private Reclamo porRevisar(boolean indicada, String direccion, boolean ubicacion) {
    Reclamo reclamo = nuevo();
    if (indicada) {
      reclamo.indicarInstalacion(50L);
    }
    if (direccion != null) {
      reclamo.indicarDireccion(direccion);
    }
    if (ubicacion) {
      reclamo.indicarUbicacion(LATITUD, LONGITUD);
    }
    reclamo.indicarDescripcion("Está apagado");
    confirmar(reclamo);
    return reclamo;
  }

  private static Reclamo nuevo() {
    return Reclamo.iniciar(CanalReclamo.SIMULADO, "chat-propuesta", AHORA);
  }

  private void confirmar(Reclamo reclamo) {
    reclamo.confirmar(AHORA);
    when(reclamos.findById(ID)).thenReturn(Optional.of(reclamo));
  }

  private void responde(String json) {
    when(modelo.proponer(any())).thenReturn(new RespuestaModelo(json, 10, 5));
  }

  private ConsultaPropuesta consulta() {
    ArgumentCaptor<ConsultaPropuesta> consulta = ArgumentCaptor.forClass(ConsultaPropuesta.class);
    verify(modelo).proponer(consulta.capture());
    return consulta.getValue();
  }

  private static CategoriaFalla categoria(Long id, String nombre) {
    CategoriaFalla categoria = mock(CategoriaFalla.class);
    when(categoria.getId()).thenReturn(id);
    when(categoria.getNombre()).thenReturn(nombre);
    return categoria;
  }
}
