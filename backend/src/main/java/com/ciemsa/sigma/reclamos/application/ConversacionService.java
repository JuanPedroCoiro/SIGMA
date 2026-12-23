package com.ciemsa.sigma.reclamos.application;

import com.ciemsa.sigma.reclamos.application.TurnoConversacion.Recepcion;
import com.ciemsa.sigma.reclamos.domain.CanalMensajeria;
import com.ciemsa.sigma.reclamos.domain.CanalNoDisponibleException;
import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje.Foto;
import com.ciemsa.sigma.reclamos.domain.FotoRechazadaException;
import com.ciemsa.sigma.reclamos.domain.MensajeEntrante;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

/**
 * La conversación con la persona (HU-22, CU-23, #184): el canal le entrega cada mensaje,
 * normalizado y sin repetidos, en el orden en que llegó. Corre en el hilo del proceso de mensajes.
 *
 * <p>No abre transacciones: las dos de {@link TurnoConversacion} son cortas, y todo lo que es red
 * (bajar una foto, el modelo de IA, contestar) pasa entre medio o después, nunca adentro.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ConversacionService {

  private final TurnoConversacion turno;
  private final InterpreteMensajes interprete;
  private final EnvioRespuestas envio;

  public void recibir(MensajeEntrante mensaje, CanalMensajeria canal) {
    Recepcion recepcion = conUnReintento(() -> turno.recibir(mensaje));
    RespuestaConversacion respuesta = recepcion.respuesta();
    if (respuesta == null) {
      FotoBajada foto =
          recepcion.bajarFoto() ? bajar((Foto) mensaje.contenido(), canal, recepcion) : null;
      // Fuera del reintento: aunque la transacción se repita, el modelo se llama una sola vez
      DatosInterpretados interpretado =
          recepcion.consulta() == null
              ? DatosInterpretados.NADA
              : interprete.interpretar(
                  recepcion.consulta().texto(), recepcion.consulta().preguntado());
      respuesta =
          conUnReintento(
              () -> turno.aplicar(recepcion.idReclamo(), mensaje.contenido(), foto, interpretado));
    }
    envio.enviar(canal, mensaje.idChat(), recepcion.idReclamo(), respuesta);
  }

  /**
   * La tarea que abandona conversaciones, u otra instancia, puede tocar el mismo reclamo a la vez:
   * el bloqueo optimista o el índice de la conversación abierta rechazan la transacción y se repite
   * una vez con los datos nuevos. El mensaje de la persona no se pierde.
   */
  private static <T> T conUnReintento(Supplier<T> transaccion) {
    try {
      return transaccion.get();
    } catch (ConcurrencyFailureException | DataIntegrityViolationException ex) {
      log.debug("Transacción de la conversación repetida: {}", ex.getClass().getSimpleName());
      return transaccion.get();
    }
  }

  private static FotoBajada bajar(Foto foto, CanalMensajeria canal, Recepcion recepcion) {
    try {
      return FotoBajada.lista(canal.descargarFoto(foto));
    } catch (FotoRechazadaException ex) {
      return FotoBajada.fallida(
          switch (ex.getMotivo()) {
            case DEMASIADO_GRANDE -> TextosConversacion.FOTO_GRANDE;
            case NO_ES_IMAGEN -> TextosConversacion.FOTO_NO_ES_IMAGEN;
          });
    } catch (CanalNoDisponibleException ex) {
      log.warn(
          "No se pudo bajar una foto del reclamo {}: {}", recepcion.idReclamo(), ex.getMessage());
      return FotoBajada.fallida(TextosConversacion.FOTO_NO_RECIBIDA);
    }
  }
}
