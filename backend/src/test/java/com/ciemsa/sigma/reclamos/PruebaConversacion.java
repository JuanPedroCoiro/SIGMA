package com.ciemsa.sigma.reclamos;

import static com.ciemsa.sigma.reclamos.api.CanalSimuladoControllerTest.JPEG;
import static org.assertj.core.api.Assertions.assertThat;

import com.ciemsa.sigma.TestcontainersConfiguration;
import com.ciemsa.sigma.reclamos.application.ProcesadorMensajes;
import com.ciemsa.sigma.reclamos.application.SimuladorCanalService;
import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje;
import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje.BotonElegido;
import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje.Texto;
import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje.Ubicacion;
import com.ciemsa.sigma.reclamos.infrastructure.simulado.CanalSimulado;
import com.ciemsa.sigma.reclamos.infrastructure.simulado.CanalSimulado.Respuesta;
import com.ciemsa.sigma.shared.archivos.AlmacenArchivos;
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
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * Lo común a los tests de la conversación (#184): una persona que escribe, toca botones y manda
 * fotos por el canal simulado, con un reloj que se adelanta a mano y sus instalaciones.
 */
@Import({TestcontainersConfiguration.class, PruebaConversacion.Reloj.class})
@SpringBootTest
public abstract class PruebaConversacion {

  private static final Instant INICIO = Instant.parse("2026-12-19T13:00:00Z");
  private static final Duration ESPERA = Duration.ofSeconds(10);
  protected static final String DONDE = "¿Dónde es?";
  protected static final String QUE_PASO = "¿Qué pasó?";
  protected static final String FOTOS = "mandá hasta 3 fotos";
  protected static final String RESUMEN = "Revisá el reclamo:";
  protected static final String NO_VIGENTE = "Esa opción ya no está vigente.";

  /** El reloj de la app en este test: se adelanta a mano. */
  public static class RelojManual extends Clock {
    private volatile Instant ahora = INICIO;

    public void fijar(Instant momento) {
      ahora = momento;
    }

    public void adelantar(Duration cuanto) {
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
  public static class Reloj {
    @Bean
    @Primary
    RelojManual relojManual() {
      return new RelojManual();
    }
  }

  @Autowired private SimuladorCanalService simulador;
  @Autowired private ProcesadorMensajes procesador;
  @Autowired protected JdbcTemplate jdbc;
  @Autowired protected RelojManual reloj;
  @MockitoSpyBean protected CanalSimulado canal;
  @MockitoSpyBean protected AlmacenArchivos almacen;

  protected String chat;

  @BeforeEach
  void prepararConversacion() {
    reloj.fijar(INICIO);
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

  // --- La persona ---

  protected Respuesta escribir(String texto) {
    return mandar(new Texto(texto));
  }

  protected Respuesta ubicar(String latitud, String longitud) {
    return mandar(new Ubicacion(new BigDecimal(latitud), new BigDecimal(longitud)));
  }

  protected Respuesta tocarValor(String valor) {
    return mandar(new BotonElegido(valor, null));
  }

  /** Toca un botón de la última respuesta. */
  protected Respuesta tocar(String etiqueta) {
    return tocarValor(valor(canal.respuestas(chat).getLast(), etiqueta));
  }

  protected Respuesta foto(String leyenda) {
    simulador.enviarFoto(chat, null, JPEG, leyenda);
    return ultima();
  }

  private Respuesta mandar(ContenidoMensaje contenido) {
    simulador.enviar(chat, null, contenido);
    return ultima();
  }

  /** Dos veces: el mensaje que confirma encola detrás la propuesta de la IA (#185). */
  private Respuesta ultima() {
    try {
      procesador.esperarCola(ESPERA);
      procesador.esperarCola(ESPERA);
    } catch (Exception ex) {
      throw new IllegalStateException(ex);
    }
    List<Respuesta> respuestas = canal.respuestas(chat);
    return respuestas.isEmpty() ? null : respuestas.getLast();
  }

  protected void hastaLaFoto() {
    escribir("CV-001");
    assertThat(escribir("Está apagado").texto()).contains(FOTOS);
  }

  protected Respuesta hastaElResumen() {
    hastaLaFoto();
    Respuesta resumen = tocar("Seguir sin foto");
    assertThat(resumen.texto()).startsWith(RESUMEN);
    return resumen;
  }

  protected static String valor(Respuesta respuesta, String etiqueta) {
    return respuesta.opciones().stream()
        .filter(o -> o.etiqueta().equals(etiqueta))
        .findFirst()
        .orElseThrow()
        .valor();
  }

  // --- La base ---

  /** El último reclamo del chat, con el código de su instalación. */
  protected Map<String, Object> reclamo() {
    return jdbc.queryForMap(
        "SELECT r.*, i.codigo FROM reclamo r LEFT JOIN instalacion i USING (id_instalacion)"
            + " WHERE r.id_chat = ? ORDER BY r.id_reclamo DESC LIMIT 1",
        chat);
  }

  protected List<String> estados() {
    return jdbc.queryForList(
        "SELECT estado FROM reclamo WHERE id_chat = ? ORDER BY id_reclamo", String.class, chat);
  }

  protected int cantidadReclamos() {
    return estados().size();
  }

  protected List<String> mensajesDeLaPersona() {
    return new ArrayList<>(
        jdbc.queryForList(
            "SELECT m.texto FROM mensaje_reclamo m JOIN reclamo r USING (id_reclamo) WHERE"
                + " r.id_chat = ? AND m.autor = 'PERSONA' ORDER BY m.enviado_en,"
                + " m.id_mensaje_reclamo",
            String.class,
            chat));
  }

  protected int cantidadFotos() {
    return jdbc.queryForObject(
        "SELECT count(*) FROM foto_reclamo JOIN reclamo USING (id_reclamo) WHERE id_chat = ?",
        Integer.class,
        chat);
  }

  protected void instalacion(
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
