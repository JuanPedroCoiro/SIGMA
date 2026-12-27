package com.ciemsa.sigma.reclamos.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.hamcrest.Matchers.hasItem;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ciemsa.sigma.administracion.Usuario;
import com.ciemsa.sigma.administracion.UsuarioRepository;
import com.ciemsa.sigma.ot.application.RegistrarIncidenteCommand;
import com.ciemsa.sigma.ot.domain.OrigenIncidente;
import com.ciemsa.sigma.reclamos.PruebaConversacion;
import com.ciemsa.sigma.reclamos.domain.ConsultaPropuesta;
import com.ciemsa.sigma.reclamos.domain.ModeloNoDisponibleException;
import com.ciemsa.sigma.reclamos.domain.MotivoDescarte;
import com.ciemsa.sigma.reclamos.domain.RespuestaModelo;
import com.ciemsa.sigma.reclamos.infrastructure.ReclamoRepository;
import com.ciemsa.sigma.reclamos.infrastructure.ia.ModeloIASimulado;
import com.ciemsa.sigma.shared.seguridad.Rol;
import com.ciemsa.sigma.shared.seguridad.UsuarioAutenticado;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.stubbing.Answer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;

/**
 * La propuesta de la IA de punta a punta (#185), con el simulado y PostgreSQL: desde «Sí, enviar»
 * hasta el Operador. Pase lo que pase con el modelo, el reclamo queda Por revisar.
 */
@TestPropertySource(
    properties = {
      "sigma.ia.proveedor=simulado",
      "sigma.ia.timeout=3s",
      "sigma.ia.tope-mensual-usd=5",
      "sigma.ia.precio-entrada-usd-por-millon=1",
      "sigma.ia.precio-salida-usd-por-millon=5"
    })
@ExtendWith(OutputCaptureExtension.class)
class PropuestaReclamoTest extends PruebaConversacion {

  private static final String DIRECCION = "cerca del arroyo";
  private static final String APAGADO = "Está todo apagado";
  private static final String COMPLETA =
      "{\"categoria\":\"Semáforo apagado\",\"codigoInstalacion\":\"PR-001\"}";

  @MockitoSpyBean private ModeloIASimulado modelo;
  @MockitoSpyBean private ClienteModelo cliente;
  @Autowired private WebApplicationContext context;
  @Autowired private ReclamoRepository reclamos;
  @Autowired private DecisionReclamoService decision;
  @Autowired private UsuarioRepository usuarios;
  @Autowired private PlatformTransactionManager transacciones;

  private MockMvc mvc;
  private UsuarioAutenticado operador;

  @BeforeEach
  void setUp() {
    jdbc.update("DELETE FROM uso_modelo_ia");
    // El kilómetro está solo en la dirección, como en los datos de desarrollo
    instalacion("PR-001", "Cruce Uno", "Ruta 9", "Km 40", "-31.501000", "-55.500000"); // 111 m
    instalacion("PR-002", "Cruce Dos", "Ruta 9", "Km 41", "-31.510000", "-55.500000"); // 1,1 km
    mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    Usuario usuario =
        usuarios.save(
            Usuario.crear(
                "Operador",
                "op-" + UUID.randomUUID() + "@ciemsa.com",
                "$2a$10$hash",
                Rol.OPERADOR,
                null));
    operador =
        new UsuarioAutenticado(
            usuario.getId(), "op@ciemsa.com", "Operador", Rol.OPERADOR, null, true, null, null);
  }

  @AfterEach
  void sinSesion() {
    SecurityContextHolder.clearContext();
  }

  // --- La propuesta ---

  @Test
  void ubicacionYDireccion_completa() {
    enviarConUbicacion(APAGADO);

    assertThat(propuesta()).containsExactly("Semáforo apagado", "PR-001");
    assertThat(reclamo()).containsEntry("estado", "POR_REVISAR").containsEntry("codigo", null);
  }

  /** Las dos son «Ruta 9» y la más cercana es la otra: solo las distingue la dirección. */
  @Test
  void rutaYKilometro_distinguePorLaDireccionDeLaInstalacion() {
    enviarConUbicacion("no anda bien el de Ruta 9 km 41");

    assertThat(propuesta()).containsExactly(null, "PR-002");
  }

  @Test
  void instalacionIndicada_soloLaCategoria() {
    hastaElResumen();
    tocar("Sí, enviar");

    assertThat(propuesta()).containsExactly("Semáforo apagado", null);
    assertThat(reclamo()).containsEntry("codigo", "CV-001");
  }

  @Test
  void ningunaDeEstas_noProponeLoQueLaPersonaDescarto() {
    escribir("/start");
    ubicar("-31.500000", "-55.500000");
    tocar("Ninguna de estas");
    escribir(APAGADO);
    tocar("Seguir sin foto");
    tocar("Sí, enviar");

    assertThat(propuesta()).containsExactly("Semáforo apagado", null);
    assertThat(consulta().instalaciones()).isEmpty();
  }

  @Test
  void ambiguo_ningunaDeLasDos() {
    hastaLaFotoConDescripcion("hace cosas raras");
    tocar("Seguir sin foto");
    tocar("Sí, enviar");

    verify(modelo).proponer(any());
    assertThat(propuesta()).containsExactly(null, null);
  }

  @Test
  void categoriaInactivaOCodigoAjeno_seDescartanSinPerderElOtro() {
    jdbc.update(
        "INSERT INTO categoria_falla (nombre, prioridad_sugerida, activa)"
            + " VALUES ('Categoría vieja', 'BAJA', FALSE) ON CONFLICT (nombre) DO NOTHING");
    responde("{\"categoria\":\"Categoría vieja\",\"codigoInstalacion\":\"PR-001\"}");
    enviarConUbicacion(APAGADO);
    assertThat(consulta().categorias()).doesNotContain("Categoría vieja").hasSize(6);
    assertThat(propuesta()).containsExactly(null, "PR-001");

    // CV-001 existe y está activa, pero no era candidata
    chat = "conv-" + UUID.randomUUID();
    responde("{\"categoria\":\"Otra\",\"codigoInstalacion\":\"CV-001\"}");
    enviarConUbicacion(APAGADO);
    assertThat(propuesta()).containsExactly("Otra", null);
  }

  // --- Qué se manda ---

  @Test
  void consulta_tapadaYSinCoordenadasNiChat() {
    enviarConUbicacion("Está apagado, soy del 099 123 456");

    ConsultaPropuesta consulta = consulta();
    assertThat(consulta.descripcion()).isEqualTo("Está apagado, soy del [teléfono]");
    assertThat(consulta.direccion()).isEqualTo(DIRECCION);
    assertThat(consulta.instalaciones())
        .extracting(ConsultaPropuesta.Candidata::codigo, ConsultaPropuesta.Candidata::metros)
        .containsExactly(tuple("PR-001", 111L), tuple("PR-002", 1112L));
  }

  // --- Cuándo ---

  @Test
  void elNumeroSaleAntesDeLlamarAlModelo_ySinTransaccionAbierta() {
    List<String> antes = new CopyOnWriteArrayList<>();
    List<Boolean> abiertas = new CopyOnWriteArrayList<>();
    doAnswer(
            i -> {
              abiertas.add(TransactionSynchronizationManager.isActualTransactionActive());
              antes.add(canal.respuestas(chat).getLast().texto());
              return i.callRealMethod();
            })
        .when(cliente)
        .llamar(eq("proponer"), any());

    enviarConUbicacion(APAGADO);

    assertThat(antes).singleElement().satisfies(texto -> assertThat(texto).contains("REC-"));
    assertThat(abiertas).containsExactly(false);
    assertThat(propuesta()).containsExactly("Semáforo apagado", "PR-001");
  }

  @Test
  void gasto_sumaAlMismoMes() {
    enviarConUbicacion(APAGADO);

    // Tres mientras faltaba el lugar y la propuesta, en la única fila del mes
    assertThat(jdbc.queryForList("SELECT llamadas FROM uso_modelo_ia", Long.class))
        .containsExactly(4L);
  }

  // --- El modelo falla ---

  static Stream<Answer<?>> fallas() {
    return Stream.of(
        i -> new RespuestaModelo("No es JSON", 10, 5),
        i -> new RespuestaModelo("{\"categoria\":\"Otra\",\"aplicar\":true}", 10, 5),
        i -> new RespuestaModelo(null, 10, 5),
        i -> {
          throw new ModeloNoDisponibleException(503);
        },
        i -> {
          throw new IllegalStateException(i.<ConsultaPropuesta>getArgument(0).descripcion());
        },
        i -> {
          new CountDownLatch(1).await(); // hasta que lo cortan
          return null;
        });
  }

  @ParameterizedTest
  @MethodSource("fallas")
  void modeloQueFalla_quedaPorRevisarYSinPropuesta(Answer<?> falla, CapturedOutput salida) {
    doAnswer(falla).when(modelo).proponer(any());

    enviarConUbicacion(APAGADO);

    verify(modelo).proponer(any());
    assertThat(reclamo()).containsEntry("estado", "POR_REVISAR");
    assertThat(propuesta()).containsExactly(null, null);
    assertThat(salida.getOut()).contains("WARN");
    sinDatosDeLaPersona(salida);
  }

  @Test
  void sinPresupuesto_noLlamaYQuedaSinPropuesta() {
    jdbc.update("INSERT INTO uso_modelo_ia (mes, costo_usd) VALUES (DATE '2026-12-01', 5)");

    enviarConUbicacion(APAGADO);

    verify(modelo, never()).proponer(any());
    assertThat(reclamo()).containsEntry("estado", "POR_REVISAR");
    assertThat(propuesta()).containsExactly(null, null);
  }

  @Test
  void logs_sinTextosDireccionNiChat(CapturedOutput salida) {
    enviarConUbicacion(APAGADO);

    assertThat(salida.getOut())
        .containsPattern("operación=proponer respondió=sí ms=\\d+")
        .contains("propuesta guardada");
    sinDatosDeLaPersona(salida);
  }

  // --- El Operador ---

  @Test
  void llegaALaBandejaAlDetalleYALaBitacoraDeLaConversion() throws Exception {
    enviarConUbicacion(APAGADO);

    mvc.perform(get("/api/v1/reclamos?estado=POR_REVISAR&size=100").with(user(operador)))
        .andExpect(status().isOk())
        .andExpect(
            jsonPath("$.contenido[?(@.id == " + idReclamo() + ")].categoriaPropuesta")
                .value(hasItem("Semáforo apagado")));
    mvc.perform(get("/api/v1/reclamos/" + idReclamo()).with(user(operador)))
        .andExpect(jsonPath("$.propuesta.categoria.nombre").value("Semáforo apagado"))
        .andExpect(jsonPath("$.propuesta.instalacion.codigo").value("PR-001"))
        .andExpect(jsonPath("$.instalacion").isEmpty());

    convertir();

    assertThat(propuestaEnLaBitacora("CONVERSION"))
        .containsEntry("categoria", id("categoria_falla", "nombre", "Semáforo apagado").toString())
        .containsEntry("instalacion", id("instalacion", "codigo", "PR-001").toString());
  }

  /** El Operador decide mientras el modelo piensa: manda su decisión. */
  @ParameterizedTest
  @ValueSource(strings = {"convertir", "descartar"})
  void decideMientrasElModeloResponde_noCambiaNada(String accion) {
    doAnswer(
            i -> {
              decidir(accion);
              return new RespuestaModelo(COMPLETA, 10, 5);
            })
        .when(modelo)
        .proponer(any());

    enviarConUbicacion(APAGADO);

    assertThat(reclamo())
        .containsEntry("estado", accion.equals("convertir") ? "CONVERTIDO" : "DESCARTADO");
    assertThat(propuesta()).containsExactly(null, null);
  }

  /**
   * La propuesta se guarda cuando el Operador ya leyó el reclamo y todavía no confirmó: su decisión
   * no da 409, y la fila y la bitácora dicen lo mismo, lo que había al decidir.
   */
  @ParameterizedTest
  @ValueSource(strings = {"convertir", "descartar"})
  void propuestaEntreLaLecturaYLaDecision_noDaConflicto(String accion) {
    responde("{}");
    enviarConUbicacion(APAGADO);
    SecurityContextHolder.getContext()
        .setAuthentication(
            new UsernamePasswordAuthenticationToken(operador, null, operador.getAuthorities()));
    TransactionTemplate otra = new TransactionTemplate(transacciones);
    otra.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

    new TransactionTemplate(transacciones)
        .executeWithoutResult(
            tx -> {
              reclamos.findById(idReclamo()).orElseThrow();
              assertThat(
                      otra.<Integer>execute(
                          t ->
                              reclamos.guardarPropuesta(
                                  idReclamo(),
                                  id("categoria_falla", "nombre", "Otra"),
                                  id("instalacion", "codigo", "PR-001"),
                                  reloj.instant())))
                  .isEqualTo(1);
              if (accion.equals("convertir")) {
                decision.convertir(idReclamo(), comando());
              } else {
                decision.descartar(idReclamo(), MotivoDescarte.BROMA, null);
              }
            });

    boolean convertido = accion.equals("convertir");
    assertThat(reclamo()).containsEntry("estado", convertido ? "CONVERTIDO" : "DESCARTADO");
    assertThat(propuesta()).containsExactly(null, null);
    assertThat(propuestaEnLaBitacora(convertido ? "CONVERSION" : "DESCARTE"))
        .containsEntry("categoria", null)
        .containsEntry("instalacion", null);
  }

  // --- Ayudas ---

  /** Con una dirección que no nombra ningún cruce y, después, la ubicación. */
  private void enviarConUbicacion(String descripcion) {
    escribir("hola");
    escribir(DIRECCION);
    assertThat(escribir(DIRECCION).texto()).contains(QUE_PASO);
    ubicar("-31.500000", "-55.500000");
    assertThat(escribir(descripcion).texto()).contains(FOTOS);
    tocar("Seguir sin foto");
    tocar("Sí, enviar");
  }

  private void hastaLaFotoConDescripcion(String descripcion) {
    escribir("CV-001");
    assertThat(escribir(descripcion).texto()).contains(FOTOS);
  }

  private void responde(String json) {
    doReturn(new RespuestaModelo(json, 10, 5)).when(modelo).proponer(any());
  }

  private ConsultaPropuesta consulta() {
    ArgumentCaptor<ConsultaPropuesta> consulta = ArgumentCaptor.forClass(ConsultaPropuesta.class);
    verify(modelo).proponer(consulta.capture());
    return consulta.getValue();
  }

  private void decidir(String accion) throws Exception {
    if (accion.equals("convertir")) {
      convertir();
    } else {
      mvc.perform(
              post("/api/v1/reclamos/" + idReclamo() + "/descartar")
                  .with(user(operador))
                  .with(csrf())
                  .contentType(MediaType.APPLICATION_JSON)
                  .content("{\"motivo\": \"BROMA\"}"))
          .andExpect(status().is2xxSuccessful());
    }
  }

  private void convertir() throws Exception {
    mvc.perform(
            post("/api/v1/reclamos/" + idReclamo() + "/convertir")
                .with(user(operador))
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"idInstalacion\": %d, \"idCategoriaFalla\": %d, \"descripcion\": \"Roja\"}"
                        .formatted(comando().idInstalacion(), comando().idCategoriaFalla())))
        .andExpect(status().isCreated());
  }

  private RegistrarIncidenteCommand comando() {
    return new RegistrarIncidenteCommand(
        id("instalacion", "codigo", "PR-002"),
        OrigenIncidente.MENSAJERIA,
        id("categoria_falla", "nombre", "Lámpara quemada"),
        null,
        "La roja no prende",
        null,
        null);
  }

  private Long idReclamo() {
    return (Long) reclamo().get("id_reclamo");
  }

  private Long id(String tabla, String columna, String valor) {
    return jdbc.queryForObject(
        "SELECT id_" + tabla + " FROM " + tabla + " WHERE " + columna + " = ?", Long.class, valor);
  }

  /** El nombre de la categoría y el código de la instalación propuestas. */
  private List<Object> propuesta() {
    Map<String, Object> fila =
        jdbc.queryForMap(
            "SELECT c.nombre, i.codigo FROM reclamo r"
                + " LEFT JOIN categoria_falla c"
                + " ON c.id_categoria_falla = r.id_categoria_falla_propuesta"
                + " LEFT JOIN instalacion i ON i.id_instalacion = r.id_instalacion_propuesta"
                + " WHERE r.id_reclamo = ?",
            idReclamo());
    return Arrays.asList(fila.get("nombre"), fila.get("codigo"));
  }

  private Map<String, Object> propuestaEnLaBitacora(String accion) {
    return jdbc.queryForMap(
        "SELECT valor_nuevo::jsonb #>> '{propuesta,idCategoriaFalla}' AS categoria,"
            + " valor_nuevo::jsonb #>> '{propuesta,idInstalacion}' AS instalacion"
            + " FROM registro_auditoria WHERE entidad = 'RECLAMO' AND id_entidad = ? AND accion = ?",
        idReclamo(),
        accion);
  }

  private void sinDatosDeLaPersona(CapturedOutput salida) {
    assertThat(salida.getAll())
        .doesNotContain(APAGADO)
        .doesNotContain(DIRECCION)
        .doesNotContain("Semáforo apagado")
        .doesNotContain(chat);
  }
}
