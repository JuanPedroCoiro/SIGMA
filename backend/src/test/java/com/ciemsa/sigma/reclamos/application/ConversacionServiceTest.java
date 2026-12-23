package com.ciemsa.sigma.reclamos.application;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ciemsa.sigma.reclamos.application.TurnoConversacion.Consulta;
import com.ciemsa.sigma.reclamos.application.TurnoConversacion.Recepcion;
import com.ciemsa.sigma.reclamos.domain.CanalMensajeria;
import com.ciemsa.sigma.reclamos.domain.CanalNoDisponibleException;
import com.ciemsa.sigma.reclamos.domain.CanalReclamo;
import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje.Texto;
import com.ciemsa.sigma.reclamos.domain.MensajeEntrante;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

/** Reintentos de la conversación (#184), sin Spring: uno por transacción y uno al enviar. */
class ConversacionServiceTest {

  private static final MensajeEntrante MENSAJE =
      new MensajeEntrante(
          CanalReclamo.SIMULADO, "chat-1", "ext-1", Instant.EPOCH, new Texto("hola"));
  private static final Recepcion RECIBIDO =
      new Recepcion(5L, false, new Consulta("hola", null), null);
  private static final RespuestaConversacion PREGUNTA = RespuestaConversacion.texto("¿Qué pasó?");

  private final TurnoConversacion turno = mock(TurnoConversacion.class);
  private final InterpreteMensajes interprete = mock(InterpreteMensajes.class);
  private final CanalMensajeria canal = mock(CanalMensajeria.class);
  private final ConversacionService servicio =
      new ConversacionService(turno, interprete, new EnvioRespuestas());

  @BeforeEach
  void setUp() {
    when(turno.recibir(MENSAJE)).thenReturn(RECIBIDO);
    when(interprete.interpretar("hola", null)).thenReturn(DatosInterpretados.NADA);
    when(turno.aplicar(5L, MENSAJE.contenido(), null, DatosInterpretados.NADA))
        .thenReturn(PREGUNTA);
  }

  @Test
  void recibir_laTareaDeAbandonoTocoElReclamo_reintentaYNoPierdeElMensaje() {
    when(turno.recibir(MENSAJE))
        .thenThrow(new ObjectOptimisticLockingFailureException("Reclamo", 5L))
        .thenReturn(RECIBIDO);

    servicio.recibir(MENSAJE, canal);

    verify(canal).enviarTexto("chat-1", "¿Qué pasó?");
  }

  @Test
  void recibir_otraInstanciaAbrioLaConversacion_reintenta() {
    when(turno.recibir(MENSAJE))
        .thenThrow(new DataIntegrityViolationException("índice único"))
        .thenReturn(RECIBIDO);

    servicio.recibir(MENSAJE, canal);

    verify(canal).enviarTexto("chat-1", "¿Qué pasó?");
  }

  @Test
  void aplicar_seRepite_elModeloSeLlamaUnaSolaVez() {
    when(turno.aplicar(5L, MENSAJE.contenido(), null, DatosInterpretados.NADA))
        .thenThrow(new ObjectOptimisticLockingFailureException("Reclamo", 5L))
        .thenReturn(PREGUNTA);

    servicio.recibir(MENSAJE, canal);

    verify(interprete, times(1)).interpretar("hola", null);
    verify(canal).enviarTexto("chat-1", "¿Qué pasó?");
  }

  @Test
  void recibir_fallaDosVeces_noInsiste() {
    when(turno.recibir(MENSAJE))
        .thenThrow(new ObjectOptimisticLockingFailureException("Reclamo", 5L));

    assertThatThrownBy(() -> servicio.recibir(MENSAJE, canal))
        .isInstanceOf(ObjectOptimisticLockingFailureException.class);
    verify(turno, times(2)).recibir(MENSAJE);
    verify(turno, times(0)).aplicar(any(), any(), any(), any());
  }

  @ParameterizedTest(name = "status {0} → {1} envíos")
  @CsvSource(
      nullValues = "sin respuesta",
      value = {"sin respuesta,2", "500,2", "503,2", "400,1", "403,1", "429,1"})
  void enviar_reintentaSoloSiElCanalFalloDeSuLado(Integer status, int envios) {
    doThrow(new CanalNoDisponibleException(CanalReclamo.SIMULADO, "sendMessage", status))
        .when(canal)
        .enviarTexto(any(), any());

    servicio.recibir(MENSAJE, canal);

    verify(canal, times(envios)).enviarTexto("chat-1", "¿Qué pasó?");
  }
}
