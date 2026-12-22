package com.ciemsa.sigma.ot.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ciemsa.sigma.shared.archivos.TipoImagen;
import com.ciemsa.sigma.shared.domain.ReglaNegocioException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class OrdenTrabajoTest {

  private static final Instant INICIO = Instant.parse("2026-11-02T13:00:00Z");
  private static final Instant LIMITE = Instant.parse("2026-11-02T21:00:00Z");
  private static final LocalDate FECHA = LocalDate.parse("2026-11-03");
  private static final Long USUARIO = 3L;
  private static final CierreTecnico CIERRE =
      new CierreTecnico("Lámpara roja quemada", "Cambio de lámpara", "Quedó funcionando");

  // --- Vencimiento (condición derivada) ---

  @Test
  void correctiva_conRegla_fechaLimiteSegunLaRegla() {
    OrdenTrabajo ot = correctiva(ReglaSLA.crear(1L, Prioridad.ALTA, 2, 8));

    assertThat(ot.getTipo()).isEqualTo(TipoOT.CORRECTIVA);
    assertThat(ot.getEstado()).isEqualTo(EstadoOT.PENDIENTE);
    assertThat(ot.getInicioSla()).isEqualTo(INICIO);
    assertThat(ot.getFechaLimite()).isEqualTo(LIMITE);
    assertThat(ot.getIdInstalacion()).isEqualTo(10L);
  }

  @Test
  void correctiva_sinRegla_quedaConSlaSinDefinir() {
    OrdenTrabajo ot = correctiva(null);

    assertThat(ot.getFechaLimite()).isNull();
    assertThat(ot.estaVencida(LIMITE.plusSeconds(3600 * 24 * 30))).isFalse();
  }

  @Test
  void preventiva_noTieneSlaNiIncidente() {
    OrdenTrabajo ot = OrdenTrabajo.preventiva(10L, "Mantenimiento preventivo", FECHA, INICIO);

    assertThat(ot.getTipo()).isEqualTo(TipoOT.PREVENTIVA);
    assertThat(ot.getEstado()).isEqualTo(EstadoOT.PENDIENTE);
    assertThat(ot.getIncidente()).isNull();
    assertThat(ot.getInicioSla()).isNull();
    assertThat(ot.getFechaLimite()).isNull();
    assertThat(ot.estaVencida(INICIO.plusSeconds(3600 * 24 * 365))).isFalse();
    assertThat(ot.getDescripcion()).isEqualTo("Mantenimiento preventivo");
    assertThat(ot.getFechaPrevista()).isEqualTo(FECHA);
    assertThat(ot.getFechaEjecucion()).isNull();
    assertThat(ot.getIdCuadrilla()).isNull();
  }

  @Test
  void preventiva_descripcionConEspacios_laGuardaSinEllos() {
    OrdenTrabajo ot = OrdenTrabajo.preventiva(10L, "  Limpiar el gabinete  ", FECHA, INICIO);

    assertThat(ot.getDescripcion()).isEqualTo("Limpiar el gabinete");
  }

  @Test
  void preventiva_sinDescripcion_lanzaReglaNegocio() {
    assertThatThrownBy(() -> OrdenTrabajo.preventiva(10L, "  ", FECHA, INICIO))
        .isInstanceOf(ReglaNegocioException.class);
  }

  @Test
  void preventiva_descripcionDemasiadoLarga_lanzaReglaNegocio() {
    String larga = "a".repeat(OrdenTrabajo.LARGO_MAXIMO_DESCRIPCION + 1);

    assertThatThrownBy(() -> OrdenTrabajo.preventiva(10L, larga, FECHA, INICIO))
        .isInstanceOf(ReglaNegocioException.class);
  }

  @Test
  void preventiva_sinFechaPrevista_lanzaNullPointer() {
    assertThatThrownBy(() -> OrdenTrabajo.preventiva(10L, "Revisión", null, INICIO))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  void liberar_preventiva_conservaLaFechaPrevista() {
    OrdenTrabajo ot = OrdenTrabajo.preventiva(10L, "Mantenimiento preventivo", FECHA, INICIO);
    ot.asignar(7L, FECHA.plusDays(2), INICIO);

    ot.liberar(INICIO.plusSeconds(60));

    assertThat(ot.getFechaEjecucion()).isNull();
    assertThat(ot.getFechaPrevista()).isEqualTo(FECHA);
  }

  @Test
  void estaVencida_antesYDespuesDelLimite() {
    OrdenTrabajo ot = correctiva(ReglaSLA.crear(1L, Prioridad.ALTA, 2, 8));

    assertThat(ot.estaVencida(LIMITE.minusSeconds(1))).isFalse();
    assertThat(ot.estaVencida(LIMITE)).isFalse();
    assertThat(ot.estaVencida(LIMITE.plusSeconds(1))).isTrue();
  }

  @Test
  void estaVencida_otCerrada_noVence() {
    OrdenTrabajo ot = correctiva(ReglaSLA.crear(1L, Prioridad.ALTA, 2, 8));
    ot.asignar(7L, FECHA, INICIO);
    ot.iniciar(INICIO);
    ot.cerrarTecnicamente(
        new CierreTecnico("Lámpara quemada", "Cambio de lámpara", null), UUID.randomUUID(), INICIO);

    assertThat(ot.estaVencida(LIMITE.plusSeconds(1))).isFalse();
  }

  @Test
  void estaVencida_otEnPausaPorClima_sigueVenciendo() {
    OrdenTrabajo ot = correctiva(ReglaSLA.crear(1L, Prioridad.ALTA, 2, 8));
    ot.pausar(MotivoPausa.CLIMA, null, 3L, INICIO);

    assertThat(ot.estaVencida(LIMITE.plusSeconds(1))).isTrue();
  }

  // --- Eventos de dominio ---

  @Test
  void extraerEventos_generadaYCambios_enOrdenYLuegoVacia() {
    OrdenTrabajo ot = correctiva(null);
    Instant asignada = INICIO.plusSeconds(60);
    Instant iniciada = INICIO.plusSeconds(120);
    ot.asignar(7L, FECHA, asignada);
    ot.iniciar(iniciada);
    ReflectionTestUtils.setField(ot, "id", 99L);

    assertThat(ot.extraerEventos(USUARIO))
        .containsExactly(
            new OrdenGenerada(99L, TipoOT.CORRECTIVA, null, USUARIO, INICIO),
            new EstadoOrdenCambiado(99L, EstadoOT.PENDIENTE, EstadoOT.ASIGNADA, USUARIO, asignada),
            new OrdenAsignada(99L, null, 7L, null, FECHA, USUARIO, asignada),
            new EstadoOrdenCambiado(
                99L, EstadoOT.ASIGNADA, EstadoOT.EN_PROCESO, USUARIO, iniciada));
    assertThat(ot.extraerEventos(USUARIO)).isEmpty();
  }

  @Test
  void extraerEventos_reasignar_soloOrdenAsignadaConLaCuadrillaAnterior() {
    OrdenTrabajo ot = correctiva(null);
    ot.asignar(7L, FECHA, INICIO);
    ReflectionTestUtils.setField(ot, "id", 99L);
    ot.extraerEventos(USUARIO);
    Instant reasignada = INICIO.plusSeconds(3600);

    ot.asignar(8L, FECHA.plusDays(1), MotivoReprogramacion.CLIMA, null, USUARIO, reasignada);

    assertThat(ot.extraerEventos(USUARIO))
        .containsExactly(
            new OrdenAsignada(
                99L,
                7L,
                8L,
                FECHA,
                FECHA.plusDays(1),
                USUARIO,
                reasignada,
                MotivoReprogramacion.CLIMA,
                null));
  }

  @Test
  void extraerEventos_mismaCuadrillaOtraFecha_ordenAsignadaConLaMismaCuadrilla() {
    OrdenTrabajo ot = correctiva(null);
    ot.asignar(7L, FECHA, INICIO);
    ReflectionTestUtils.setField(ot, "id", 99L);
    ot.extraerEventos(USUARIO);

    ot.asignar(
        7L, FECHA.plusDays(2), MotivoReprogramacion.CLIMA, null, USUARIO, INICIO.plusSeconds(60));

    assertThat(ot.extraerEventos(USUARIO))
        .containsExactly(
            new OrdenAsignada(
                99L,
                7L,
                7L,
                FECHA,
                FECHA.plusDays(2),
                USUARIO,
                INICIO.plusSeconds(60),
                MotivoReprogramacion.CLIMA,
                null));
  }

  @Test
  void extraerEventos_mismaCuadrillaYMismaFecha_noAgregaEvento() {
    OrdenTrabajo ot = correctiva(null);
    ot.asignar(7L, FECHA, INICIO);
    ReflectionTestUtils.setField(ot, "id", 99L);
    ot.extraerEventos(USUARIO);

    ot.asignar(7L, FECHA, INICIO.plusSeconds(60));

    assertThat(ot.extraerEventos(USUARIO)).isEmpty();
    assertThat(ot.getTramos()).hasSize(1);
  }

  @Test
  void extraerEventos_asignarEnProceso_noAgregaOrdenAsignada() {
    OrdenTrabajo ot = correctiva(null);
    ot.asignar(7L, FECHA, INICIO);
    ot.iniciar(INICIO);
    ReflectionTestUtils.setField(ot, "id", 99L);
    ot.extraerEventos(USUARIO);

    assertThatThrownBy(() -> ot.asignar(8L, FECHA, INICIO))
        .isInstanceOf(TransicionInvalidaException.class);
    assertThat(ot.extraerEventos(USUARIO)).isEmpty();
  }

  @Test
  void extraerEventos_transicionInvalida_noAgregaEvento() {
    OrdenTrabajo ot = OrdenTrabajo.preventiva(10L, "Mantenimiento preventivo", FECHA, INICIO);
    ReflectionTestUtils.setField(ot, "id", 5L);
    ot.extraerEventos(USUARIO);

    assertThatThrownBy(() -> ot.validar("Sin enlace", INICIO))
        .isInstanceOf(TransicionInvalidaException.class);
    assertThat(ot.extraerEventos(USUARIO)).isEmpty();
  }

  @Test
  void extraerEventos_otSinGuardar_lanzaIllegalState() {
    OrdenTrabajo ot = OrdenTrabajo.preventiva(10L, "Mantenimiento preventivo", FECHA, INICIO);

    assertThatThrownBy(() -> ot.extraerEventos(USUARIO)).isInstanceOf(IllegalStateException.class);
  }

  @Test
  void extraerEventos_anular_cambioDeEstadoYOrdenAnuladaConMotivoYUsuario() {
    OrdenTrabajo ot = correctiva(null);
    ReflectionTestUtils.setField(ot, "id", 99L);
    ot.extraerEventos(USUARIO);
    Instant anulada = INICIO.plusSeconds(60);

    ot.anular("  Duplicada  ", 4L, anulada);

    assertThat(ot.extraerEventos(4L))
        .containsExactly(
            new EstadoOrdenCambiado(99L, EstadoOT.PENDIENTE, EstadoOT.ANULADA, 4L, anulada),
            new OrdenAnulada(99L, "Duplicada", 4L, anulada));
  }

  @Test
  void extraerEventos_anulacionRechazada_noAgregaEventos() {
    OrdenTrabajo ot = correctiva(null);
    ReflectionTestUtils.setField(ot, "id", 99L);
    ot.extraerEventos(USUARIO);

    assertThatThrownBy(() -> ot.anular(" ", 4L, INICIO)).isInstanceOf(ReglaNegocioException.class);
    assertThat(ot.extraerEventos(4L)).isEmpty();
  }

  // --- Inicio y cierre técnico (HU-07) ---

  @Test
  void iniciar_registraLaHoraDeInicio() {
    OrdenTrabajo ot = correctiva(null);
    ot.asignar(7L, FECHA, INICIO);
    Instant iniciada = INICIO.plusSeconds(600);

    ot.iniciar(iniciada);

    assertThat(ot.getIniciadaEn()).isEqualTo(iniciada);
    assertThat(ot.getCerradaEn()).isNull();
    assertThat(ot.getCierre()).isNull();
  }

  @Test
  void iniciar_otraVezTrasUnaObservacion_conservaElPrimerInicio() {
    OrdenTrabajo ot = correctiva(null);
    ot.asignar(7L, FECHA, INICIO);
    ot.iniciar(INICIO);
    ot.cerrarTecnicamente(CIERRE, UUID.randomUUID(), INICIO.plusSeconds(60));
    ot.observar("Falta la foto del después", INICIO.plusSeconds(120));

    ot.iniciar(INICIO.plusSeconds(180));

    assertThat(ot.getIniciadaEn()).isEqualTo(INICIO);
  }

  @Test
  void iniciar_transicionInvalida_noRegistraElInicio() {
    OrdenTrabajo ot = correctiva(null);

    assertThatThrownBy(() -> ot.iniciar(INICIO)).isInstanceOf(TransicionInvalidaException.class);
    assertThat(ot.getIniciadaEn()).isNull();
  }

  @Test
  void cerrarTecnicamente_guardaLosDatosLaFechaYLaOperacion() {
    OrdenTrabajo ot = enProceso();
    UUID operacion = UUID.randomUUID();
    Instant cerrada = INICIO.plusSeconds(3600);

    ot.cerrarTecnicamente(CIERRE, operacion, cerrada);

    assertThat(ot.getEstado()).isEqualTo(EstadoOT.CERRADA_TECNICA);
    assertThat(ot.getCierre()).isEqualTo(CIERRE);
    assertThat(ot.getCerradaEn()).isEqualTo(cerrada);
    assertThat(ot.getIdOperacionCierre()).isEqualTo(operacion);
    assertThat(ot.cerradaCon(operacion)).isTrue();
    assertThat(ot.cerradaCon(UUID.randomUUID())).isFalse();
    assertThat(ot.cerradaCon(null)).isFalse();
  }

  @Test
  void cerrarTecnicamente_desdeAsignada_lanzaTransicionInvalidaSinGuardarDatos() {
    OrdenTrabajo ot = correctiva(null);
    ot.asignar(7L, FECHA, INICIO);
    UUID operacion = UUID.randomUUID();

    assertThatThrownBy(() -> ot.cerrarTecnicamente(CIERRE, operacion, INICIO))
        .isInstanceOf(TransicionInvalidaException.class);
    assertThat(ot.getCierre()).isNull();
    assertThat(ot.cerradaCon(operacion)).isFalse();
  }

  @Test
  void extraerEventos_cerrar_cambioDeEstadoACerradaTecnica() {
    OrdenTrabajo ot = enProceso();
    ReflectionTestUtils.setField(ot, "id", 99L);
    ot.extraerEventos(USUARIO);
    Instant cerrada = INICIO.plusSeconds(3600);

    ot.cerrarTecnicamente(CIERRE, UUID.randomUUID(), cerrada);

    assertThat(ot.extraerEventos(USUARIO))
        .containsExactly(
            new EstadoOrdenCambiado(
                99L, EstadoOT.EN_PROCESO, EstadoOT.CERRADA_TECNICA, USUARIO, cerrada));
  }

  // --- Validar u observar (HU-09) ---

  @Test
  void extraerEventos_observar_cambioDeEstadoYOrdenObservadaConElMotivo() {
    OrdenTrabajo ot = enProceso();
    ReflectionTestUtils.setField(ot, "id", 99L);
    ot.cerrarTecnicamente(CIERRE, UUID.randomUUID(), INICIO.plusSeconds(60));
    ot.extraerEventos(USUARIO);
    Instant observada = INICIO.plusSeconds(120);

    ot.observar("  Falta la foto del después  ", observada);

    assertThat(ot.extraerEventos(4L))
        .containsExactly(
            new EstadoOrdenCambiado(
                99L, EstadoOT.CERRADA_TECNICA, EstadoOT.ASIGNADA, 4L, observada),
            new OrdenObservada(99L, "Falta la foto del después", 4L, observada));
  }

  @Test
  void observar_motivoDeMasDe500_lanzaReglaNegocioSinEventos() {
    OrdenTrabajo ot = enProceso();
    ReflectionTestUtils.setField(ot, "id", 99L);
    ot.cerrarTecnicamente(CIERRE, UUID.randomUUID(), INICIO.plusSeconds(60));
    ot.extraerEventos(USUARIO);

    assertThatThrownBy(() -> ot.observar("x".repeat(501), INICIO.plusSeconds(120)))
        .isInstanceOf(ReglaNegocioException.class);

    assertThat(ot.extraerEventos(4L)).isEmpty();
  }

  @Test
  void observarYCerrarDeNuevo_elCierreNuevoPisaAlAnteriorYQuedaLaObservacion() {
    OrdenTrabajo ot = enProceso();
    ot.cerrarTecnicamente(CIERRE, UUID.randomUUID(), INICIO.plusSeconds(60));
    ot.observar("Falta la foto del después", INICIO.plusSeconds(120));
    ot.iniciar(INICIO.plusSeconds(180));
    CierreTecnico segundo = new CierreTecnico("Lámpara roja quemada", "Cambio y foto", null);

    ot.cerrarTecnicamente(segundo, UUID.randomUUID(), INICIO.plusSeconds(240));

    assertThat(ot.getCierre()).isEqualTo(segundo);
    assertThat(ot.getCerradaEn()).isEqualTo(INICIO.plusSeconds(240));
    assertThat(ot.getMotivoObservacion()).isEqualTo("Falta la foto del después");
  }

  // --- Verificación remota (HU-09, CU-5 3b) ---

  @Test
  void verificar_comunica_guardaElResultadoYSigueCerrada() {
    OrdenTrabajo ot = cerrada();
    Instant verificada = INICIO.plusSeconds(120);

    ot.verificar(ResultadoVerificacion.COMUNICA, "  Comunica desde las 10  ", verificada);

    assertThat(ot.getEstado()).isEqualTo(EstadoOT.CERRADA_TECNICA);
    assertThat(ot.getResultadoVerificacion()).isEqualTo(ResultadoVerificacion.COMUNICA);
    assertThat(ot.getComentarioVerificacion()).isEqualTo("Comunica desde las 10");
    assertThat(ot.getVerificadaEn()).isEqualTo(verificada);
    assertThat(ot.getMotivoObservacion()).isNull();
  }

  @Test
  void verificar_comentarioEnBlanco_quedaSinComentario() {
    OrdenTrabajo ot = cerrada();

    ot.verificar(ResultadoVerificacion.COMUNICA, "   ", INICIO.plusSeconds(120));

    assertThat(ot.getComentarioVerificacion()).isNull();
  }

  @Test
  void verificar_noComunica_vuelveAAsignadaALaMismaCuadrillaConElMotivo() {
    OrdenTrabajo ot = cerrada();

    ot.verificar(
        ResultadoVerificacion.NO_COMUNICA, "Sin respuesta al ping", INICIO.plusSeconds(120));

    assertThat(ot.getEstado()).isEqualTo(EstadoOT.ASIGNADA);
    assertThat(ot.getIdCuadrilla()).isEqualTo(7L);
    assertThat(ot.getMotivoObservacion())
        .isEqualTo("Verificación remota: no comunica. Sin respuesta al ping");
    assertThat(ot.getObservadaEn()).isEqualTo(INICIO.plusSeconds(120));
  }

  @Test
  void verificar_noComunicaSinComentario_motivoSoloConElPrefijo() {
    OrdenTrabajo ot = cerrada();

    ot.verificar(ResultadoVerificacion.NO_COMUNICA, null, INICIO.plusSeconds(120));

    assertThat(ot.getMotivoObservacion()).isEqualTo("Verificación remota: no comunica.");
  }

  @Test
  void verificar_comentarioMaximo_elMotivoEntraEnLaObservacion() {
    OrdenTrabajo ot = cerrada();
    String comentario = "x".repeat(OrdenTrabajo.LARGO_MAXIMO_COMENTARIO_VERIFICACION);

    ot.verificar(ResultadoVerificacion.NO_COMUNICA, comentario, INICIO.plusSeconds(120));

    assertThat(ot.getMotivoObservacion()).hasSizeLessThanOrEqualTo(500).endsWith(comentario);
  }

  @Test
  void verificar_comentarioDeMasDe450_lanzaReglaNegocioYNoCambia() {
    OrdenTrabajo ot = cerrada();
    ReflectionTestUtils.setField(ot, "id", 99L);
    ot.extraerEventos(USUARIO);
    String largo = "x".repeat(OrdenTrabajo.LARGO_MAXIMO_COMENTARIO_VERIFICACION + 1);

    assertThatThrownBy(
            () -> ot.verificar(ResultadoVerificacion.NO_COMUNICA, largo, INICIO.plusSeconds(120)))
        .isInstanceOf(ReglaNegocioException.class);

    assertThat(ot.getEstado()).isEqualTo(EstadoOT.CERRADA_TECNICA);
    assertThat(ot.getResultadoVerificacion()).isNull();
    assertThat(ot.extraerEventos(4L)).isEmpty();
  }

  @Test
  void extraerEventos_verificarComunica_soloOrdenVerificada() {
    OrdenTrabajo ot = cerrada();
    ReflectionTestUtils.setField(ot, "id", 99L);
    ot.extraerEventos(USUARIO);
    Instant verificada = INICIO.plusSeconds(120);

    ot.verificar(ResultadoVerificacion.COMUNICA, null, verificada);

    assertThat(ot.extraerEventos(4L))
        .containsExactly(
            new OrdenVerificada(99L, ResultadoVerificacion.COMUNICA, null, 4L, verificada));
  }

  @Test
  void extraerEventos_verificarNoComunica_cambioDeEstadoYOrdenVerificadaSinOrdenObservada() {
    OrdenTrabajo ot = cerrada();
    ReflectionTestUtils.setField(ot, "id", 99L);
    ot.extraerEventos(USUARIO);
    Instant verificada = INICIO.plusSeconds(120);

    ot.verificar(ResultadoVerificacion.NO_COMUNICA, " Apagado ", verificada);

    assertThat(ot.extraerEventos(4L))
        .containsExactly(
            new EstadoOrdenCambiado(
                99L, EstadoOT.CERRADA_TECNICA, EstadoOT.ASIGNADA, 4L, verificada),
            new OrdenVerificada(99L, ResultadoVerificacion.NO_COMUNICA, "Apagado", 4L, verificada));
  }

  @Test
  void validar_sinVerificacionNiMotivo_lanzaVerificacionFaltanteYNoCambia() {
    OrdenTrabajo ot = cerrada();

    for (String motivo : new String[] {null, "   "}) {
      assertThatThrownBy(() -> ot.validar(motivo, INICIO.plusSeconds(120)))
          .isInstanceOf(VerificacionFaltanteException.class)
          .extracting("tipo")
          .isEqualTo("verificacion-faltante");
    }
    assertThat(ot.getEstado()).isEqualTo(EstadoOT.CERRADA_TECNICA);
    assertThat(ot.getValidadaEn()).isNull();
  }

  @Test
  void validar_sinVerificacionConMotivo_loGuardaYPublicaOrdenValidadaSinVerificacion() {
    OrdenTrabajo ot = cerrada();
    ReflectionTestUtils.setField(ot, "id", 99L);
    ot.extraerEventos(USUARIO);
    Instant validada = INICIO.plusSeconds(120);

    ot.validar("  El cruce no tiene enlace  ", validada);

    assertThat(ot.getEstado()).isEqualTo(EstadoOT.VALIDADA);
    assertThat(ot.getMotivoSinVerificacion()).isEqualTo("El cruce no tiene enlace");
    assertThat(ot.extraerEventos(1L))
        .containsExactly(
            new EstadoOrdenCambiado(99L, EstadoOT.CERRADA_TECNICA, EstadoOT.VALIDADA, 1L, validada),
            new OrdenValidadaSinVerificacion(99L, "El cruce no tiene enlace", 1L, validada));
  }

  @Test
  void validar_motivoDeMasDe500_lanzaReglaNegocio() {
    OrdenTrabajo ot = cerrada();

    assertThatThrownBy(() -> ot.validar("x".repeat(501), INICIO.plusSeconds(120)))
        .isInstanceOf(ReglaNegocioException.class);
    assertThat(ot.getEstado()).isEqualTo(EstadoOT.CERRADA_TECNICA);
  }

  @Test
  void validar_conComunica_ignoraElMotivoYSoloCambiaElEstado() {
    OrdenTrabajo ot = cerrada();
    ot.verificar(ResultadoVerificacion.COMUNICA, null, INICIO.plusSeconds(120));
    ReflectionTestUtils.setField(ot, "id", 99L);
    ot.extraerEventos(USUARIO);
    Instant validada = INICIO.plusSeconds(180);

    ot.validar("No hacía falta", validada);

    assertThat(ot.getEstado()).isEqualTo(EstadoOT.VALIDADA);
    assertThat(ot.getMotivoSinVerificacion()).isNull();
    assertThat(ot.extraerEventos(1L))
        .containsExactly(
            new EstadoOrdenCambiado(
                99L, EstadoOT.CERRADA_TECNICA, EstadoOT.VALIDADA, 1L, validada));
  }

  @Test
  void noComunicaYCerrarDeNuevo_laVerificacionAnteriorSeBorra() {
    OrdenTrabajo ot = cerrada();
    ot.verificar(ResultadoVerificacion.NO_COMUNICA, "Apagado", INICIO.plusSeconds(120));
    ot.iniciar(INICIO.plusSeconds(180));

    ot.cerrarTecnicamente(CIERRE, UUID.randomUUID(), INICIO.plusSeconds(240));

    assertThat(ot.getResultadoVerificacion()).isNull();
    assertThat(ot.getComentarioVerificacion()).isNull();
    assertThat(ot.getVerificadaEn()).isNull();
    assertThatThrownBy(() -> ot.validar(null, INICIO.plusSeconds(300)))
        .isInstanceOf(VerificacionFaltanteException.class);
  }

  // --- Verificación solo en las de monitoreo (#167) ---

  @Test
  void requiereVerificacion_soloLaDeUnIncidenteDeMonitoreo() {
    assertThat(cerrada().requiereVerificacion()).isTrue();
    assertThat(cerrada(OrigenIncidente.RECLAMO_ORGANISMO).requiereVerificacion()).isFalse();
    assertThat(preventivaCerrada().requiereVerificacion()).isFalse();
  }

  @Test
  void requiereVerificacion_porOrigen_soloMonitoreo() {
    assertThat(OrdenTrabajo.requiereVerificacion(OrigenIncidente.MONITOREO)).isTrue();
    assertThat(OrdenTrabajo.requiereVerificacion(OrigenIncidente.RECLAMO_ORGANISMO)).isFalse();
    assertThat(OrdenTrabajo.requiereVerificacion(null)).isFalse();
  }

  @Test
  void validar_reclamoSinVerificacionNiMotivo_quedaValidadaSinEventoDeVerificacion() {
    assertValidaSinVerificacion(cerrada(OrigenIncidente.RECLAMO_ORGANISMO));
  }

  @Test
  void validar_preventivaSinVerificacionNiMotivo_quedaValidadaSinEventoDeVerificacion() {
    assertValidaSinVerificacion(preventivaCerrada());
  }

  @Test
  void verificar_reclamo_lanzaVerificacionNoAplicaYNoCambia() {
    assertVerificarNoAplica(cerrada(OrigenIncidente.RECLAMO_ORGANISMO));
  }

  @Test
  void verificar_preventiva_lanzaVerificacionNoAplicaYNoCambia() {
    assertVerificarNoAplica(preventivaCerrada());
  }

  /** Sin verificación no pide el motivo, lo ignora si viene y no publica SIN_VERIFICAR. */
  private static void assertValidaSinVerificacion(OrdenTrabajo ot) {
    ReflectionTestUtils.setField(ot, "id", 99L);
    ot.extraerEventos(USUARIO);
    Instant validada = INICIO.plusSeconds(120);

    ot.validar("No hacía falta", validada);

    assertThat(ot.getEstado()).isEqualTo(EstadoOT.VALIDADA);
    assertThat(ot.getValidadaEn()).isEqualTo(validada);
    assertThat(ot.getMotivoSinVerificacion()).isNull();
    assertThat(ot.extraerEventos(1L))
        .containsExactly(
            new EstadoOrdenCambiado(
                99L, EstadoOT.CERRADA_TECNICA, EstadoOT.VALIDADA, 1L, validada));
  }

  private static void assertVerificarNoAplica(OrdenTrabajo ot) {
    ReflectionTestUtils.setField(ot, "id", 99L);
    ot.extraerEventos(USUARIO);

    for (ResultadoVerificacion resultado : ResultadoVerificacion.values()) {
      assertThatThrownBy(() -> ot.verificar(resultado, null, INICIO.plusSeconds(120)))
          .isInstanceOf(VerificacionNoAplicaException.class)
          .extracting("tipo")
          .isEqualTo("verificacion-no-aplica");
    }
    assertThat(ot.getEstado()).isEqualTo(EstadoOT.CERRADA_TECNICA);
    assertThat(ot.getResultadoVerificacion()).isNull();
    assertThat(ot.extraerEventos(1L)).isEmpty();
  }

  @Test
  void cerradaEnPlazo_justoEnElLimite_cumple() {
    OrdenTrabajo ot = correctiva(ReglaSLA.crear(1L, Prioridad.ALTA, 2, 8));
    ot.asignar(7L, FECHA, INICIO);
    ot.iniciar(INICIO);

    ot.cerrarTecnicamente(CIERRE, UUID.randomUUID(), LIMITE);

    assertThat(ot.cerradaEnPlazo()).isTrue();
  }

  @Test
  void cerradaEnPlazo_despuesDelLimite_noCumpleAunqueSeValideAntes() {
    OrdenTrabajo ot = correctiva(ReglaSLA.crear(1L, Prioridad.ALTA, 2, 8));
    ot.asignar(7L, FECHA, INICIO);
    ot.iniciar(INICIO);
    ot.cerrarTecnicamente(CIERRE, UUID.randomUUID(), LIMITE.plusSeconds(1));

    ot.validar("Sin enlace", LIMITE.plusSeconds(60));

    assertThat(ot.cerradaEnPlazo()).isFalse();
  }

  @Test
  void cerradaEnPlazo_sinSlaOSinCerrar_esNull() {
    OrdenTrabajo sinSla = enProceso();
    sinSla.cerrarTecnicamente(CIERRE, UUID.randomUUID(), INICIO.plusSeconds(60));
    OrdenTrabajo sinCerrar = correctiva(ReglaSLA.crear(1L, Prioridad.ALTA, 2, 8));

    assertThat(sinSla.cerradaEnPlazo()).isNull();
    assertThat(sinCerrar.cerradaEnPlazo()).isNull();
  }

  @Test
  void cerradaEnPlazo_observadaYCerradaDeNuevoDespuesDelLimite_noCumple() {
    // #116: cuenta el último cierre; el observado no resolvió la falla.
    OrdenTrabajo ot = correctiva(ReglaSLA.crear(1L, Prioridad.ALTA, 2, 8));
    ot.asignar(7L, FECHA, INICIO);
    ot.iniciar(INICIO);
    ot.cerrarTecnicamente(CIERRE, UUID.randomUUID(), LIMITE.minusSeconds(3600));
    assertThat(ot.cerradaEnPlazo()).isTrue();

    ot.observar("Falta la foto del después", LIMITE.minusSeconds(1800));
    ot.iniciar(LIMITE.minusSeconds(600));
    ot.cerrarTecnicamente(CIERRE, UUID.randomUUID(), LIMITE.plusSeconds(600));

    assertThat(ot.cerradaEnPlazo()).isFalse();
  }

  @Test
  void liberar_observada_vuelveAPendienteConLaObservacion() {
    // #116: la observación sigue con la OT y la ve la cuadrilla que la tome.
    OrdenTrabajo ot = enProceso();
    ot.cerrarTecnicamente(CIERRE, UUID.randomUUID(), INICIO.plusSeconds(60));
    ot.observar("Falta la foto del después", INICIO.plusSeconds(120));

    ot.liberar(INICIO.plusSeconds(180));

    assertThat(ot.getEstado()).isEqualTo(EstadoOT.PENDIENTE);
    assertThat(ot.getIdCuadrilla()).isNull();
    assertThat(ot.getMotivoObservacion()).isEqualTo("Falta la foto del después");
  }

  @Test
  void momentosFaltantes_soloCuentaLasFotosDelCierrePosteriorALaObservacion() {
    OrdenTrabajo ot = enProceso();
    ot.cerrarTecnicamente(CIERRE, UUID.randomUUID(), INICIO.plusSeconds(60));
    Adjunto antesViejo = foto(MomentoFoto.ANTES, INICIO.plusSeconds(60));
    Adjunto despuesViejo = foto(MomentoFoto.DESPUES, INICIO.plusSeconds(60));
    assertThat(ot.momentosFaltantes(List.of(antesViejo, despuesViejo))).isEmpty();

    ot.observar("Las fotos no se ven", INICIO.plusSeconds(120));
    Adjunto despuesNuevo = foto(MomentoFoto.DESPUES, INICIO.plusSeconds(240));

    assertThat(ot.momentosFaltantes(List.of(antesViejo, despuesViejo, despuesNuevo)))
        .containsExactly(MomentoFoto.ANTES);
  }

  @Test
  void momentosFaltantes_conSoloDurante_faltanAntesYDespues() {
    OrdenTrabajo ot = enProceso();

    assertThat(ot.momentosFaltantes(List.of(foto(MomentoFoto.DURANTE, INICIO))))
        .containsExactly(MomentoFoto.ANTES, MomentoFoto.DESPUES);
  }

  private static Adjunto foto(MomentoFoto momento, Instant creadaEn) {
    Adjunto foto = Adjunto.fotoDeCierre(1L, momento, "f.jpg", TipoImagen.JPEG, 10, "x", 5L);
    ReflectionTestUtils.setField(foto, "creadoEn", creadaEn);
    return foto;
  }

  private static OrdenTrabajo enProceso() {
    OrdenTrabajo ot = correctiva(null);
    ot.asignar(7L, FECHA, INICIO);
    ot.iniciar(INICIO);
    return ot;
  }

  /**
   * De un incidente de monitoreo, en proceso con la cuadrilla 7 y cerrada técnicamente un minuto
   * después del inicio.
   */
  private static OrdenTrabajo cerrada() {
    return cerrada(OrigenIncidente.MONITOREO);
  }

  private static OrdenTrabajo cerrada(OrigenIncidente origen) {
    return cerrar(correctiva(origen, null));
  }

  private static OrdenTrabajo preventivaCerrada() {
    return cerrar(OrdenTrabajo.preventiva(10L, "Mantenimiento preventivo", FECHA, INICIO));
  }

  private static OrdenTrabajo cerrar(OrdenTrabajo ot) {
    ot.asignar(7L, FECHA, INICIO);
    ot.iniciar(INICIO);
    ot.cerrarTecnicamente(CIERRE, UUID.randomUUID(), INICIO.plusSeconds(60));
    return ot;
  }

  private static OrdenTrabajo correctiva(ReglaSLA regla) {
    return correctiva(OrigenIncidente.MONITOREO, regla);
  }

  private static OrdenTrabajo correctiva(OrigenIncidente origen, ReglaSLA regla) {
    return Incidente.registrar(10L, origen, 2L, Prioridad.ALTA, "Apagado", 3L)
        .generarOrdenCorrectiva(INICIO, regla);
  }

  // --- Tramos por cuadrilla (HU-05) ---

  @Test
  void asignar_pendiente_abreUnTramoDeLaCuadrilla() {
    OrdenTrabajo ot = correctiva(null);

    ot.asignar(7L, FECHA, INICIO);

    assertThat(ot.getTramos())
        .singleElement()
        .satisfies(
            tramo -> {
              assertThat(tramo.getIdCuadrilla()).isEqualTo(7L);
              assertThat(tramo.getDesde()).isEqualTo(INICIO);
              assertThat(tramo.estaAbierto()).isTrue();
            });
  }

  @Test
  void asignar_otraCuadrilla_cierraElTramoAnteriorYAbreOtro() {
    OrdenTrabajo ot = correctiva(null);
    Instant despues = INICIO.plusSeconds(3600);
    ot.asignar(7L, FECHA, INICIO);

    ot.asignar(8L, FECHA, despues);

    assertThat(ot.getTramos()).hasSize(2);
    assertThat(ot.getTramos().getFirst().getHasta()).isEqualTo(despues);
    assertThat(ot.tramoAbierto())
        .hasValueSatisfying(tramo -> assertThat(tramo.getIdCuadrilla()).isEqualTo(8L));
  }

  @Test
  void asignar_mismaCuadrillaOtraFecha_soloCambiaLaFecha() {
    OrdenTrabajo ot = correctiva(null);
    ot.asignar(7L, FECHA, INICIO);

    ot.asignar(
        7L, FECHA.plusDays(1), MotivoReprogramacion.CLIMA, null, USUARIO, INICIO.plusSeconds(3600));

    assertThat(ot.getTramos()).hasSize(1);
    assertThat(ot.getReprogramaciones()).hasSize(1);
    assertThat(ot.getFechaEjecucion()).isEqualTo(FECHA.plusDays(1));
  }

  @Test
  void liberar_asignada_cierraElTramo() {
    OrdenTrabajo ot = correctiva(null);
    ot.asignar(7L, FECHA, INICIO);

    ot.liberar(INICIO.plusSeconds(3600));

    assertThat(ot.tramoAbierto()).isEmpty();
    assertThat(ot.getTramos().getFirst().getHasta()).isEqualTo(INICIO.plusSeconds(3600));
  }

  @Test
  void anular_asignada_cierraElTramo() {
    OrdenTrabajo ot = correctiva(null);
    ot.asignar(7L, FECHA, INICIO);

    ot.anular("Incidente duplicado", 3L, INICIO.plusSeconds(3600));

    assertThat(ot.tramoAbierto()).isEmpty();
  }

  @Test
  void anular_enPausaDesdeAsignada_cierraElTramoYLaPausa() {
    OrdenTrabajo ot = correctiva(null);
    ot.asignar(7L, FECHA, INICIO);
    ot.pausar(MotivoPausa.TERCERO, "UTE", 3L, INICIO.plusSeconds(60));

    ot.anular("El tercero resolvió la falla", 3L, INICIO.plusSeconds(3600));

    assertThat(ot.getEstado()).isEqualTo(EstadoOT.ANULADA);
    assertThat(ot.tramoAbierto()).isEmpty();
    assertThat(ot.pausaAbierta()).isEmpty();
  }

  @Test
  void anular_sinMotivo_noCierraElTramo() {
    OrdenTrabajo ot = correctiva(null);
    ot.asignar(7L, FECHA, INICIO);

    assertThatThrownBy(() -> ot.anular(" ", 3L, INICIO.plusSeconds(3600)))
        .isInstanceOf(ReglaNegocioException.class);
    assertThat(ot.tramoAbierto()).isPresent();
  }

  // --- Tomar y liberar (HU-20) ---

  @Test
  void tomar_pendiente_abreElTramoConLaFechaDeHoy() {
    OrdenTrabajo ot = correctiva(null);

    ot.tomar(7L, FECHA, INICIO);

    assertThat(ot.getEstado()).isEqualTo(EstadoOT.ASIGNADA);
    assertThat(ot.getIdCuadrilla()).isEqualTo(7L);
    assertThat(ot.getFechaEjecucion()).isEqualTo(FECHA);
    assertThat(ot.tramoAbierto())
        .hasValueSatisfying(tramo -> assertThat(tramo.getIdCuadrilla()).isEqualTo(7L));
  }

  @Test
  void tomar_yaAsignada_lanzaTransicionInvalidaYNoLaQuita() {
    OrdenTrabajo ot = correctiva(null);
    ot.tomar(7L, FECHA, INICIO);

    assertThatThrownBy(() -> ot.tomar(8L, FECHA, INICIO.plusSeconds(1)))
        .isInstanceOf(TransicionInvalidaException.class);
    assertThat(ot.getIdCuadrilla()).isEqualTo(7L);
    assertThat(ot.getTramos()).hasSize(1);
  }

  @Test
  void extraerEventos_tomar_cambioDeEstadoYAsignacionSinCuadrillaAnterior() {
    OrdenTrabajo ot = correctiva(null);
    ReflectionTestUtils.setField(ot, "id", 99L);
    ot.extraerEventos(USUARIO);

    ot.tomar(7L, FECHA, INICIO);

    assertThat(ot.extraerEventos(5L))
        .containsExactly(
            new EstadoOrdenCambiado(99L, EstadoOT.PENDIENTE, EstadoOT.ASIGNADA, 5L, INICIO),
            new OrdenAsignada(99L, null, 7L, null, FECHA, 5L, INICIO));
  }

  @Test
  void liberar_enProceso_quitaCuadrillaYFechaYConservaElInicio() {
    OrdenTrabajo ot = enProceso();
    Instant liberada = INICIO.plusSeconds(3600);

    ot.liberar(liberada);

    assertThat(ot.getEstado()).isEqualTo(EstadoOT.PENDIENTE);
    assertThat(ot.getIdCuadrilla()).isNull();
    assertThat(ot.getFechaEjecucion()).isNull();
    assertThat(ot.getIniciadaEn()).isEqualTo(INICIO);
    assertThat(ot.tramoAbierto()).isEmpty();
  }

  @Test
  void extraerEventos_liberar_cambioDeEstadoYOrdenLiberadaConLaCuadrilla() {
    OrdenTrabajo ot = enProceso();
    ReflectionTestUtils.setField(ot, "id", 99L);
    ot.extraerEventos(USUARIO);
    Instant liberada = INICIO.plusSeconds(3600);

    ot.liberar(liberada);

    assertThat(ot.extraerEventos(5L))
        .containsExactly(
            new EstadoOrdenCambiado(99L, EstadoOT.EN_PROCESO, EstadoOT.PENDIENTE, 5L, liberada),
            new OrdenLiberada(99L, 7L, 5L, liberada));
  }

  @Test
  void liberarYTomarOtraCuadrilla_dosTramosYElPrimerInicio() {
    OrdenTrabajo ot = enProceso();
    Instant liberada = INICIO.plusSeconds(3600);
    Instant tomada = INICIO.plusSeconds(7200);

    ot.liberar(liberada);
    ot.tomar(8L, FECHA, tomada);
    ot.iniciar(tomada);

    assertThat(ot.getTramos()).hasSize(2);
    assertThat(ot.getTramos().getFirst().getHasta()).isEqualTo(liberada);
    assertThat(ot.tramoAbierto())
        .hasValueSatisfying(tramo -> assertThat(tramo.getIdCuadrilla()).isEqualTo(8L));
    assertThat(ot.getIniciadaEn()).isEqualTo(INICIO);
  }
}
