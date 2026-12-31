package com.ciemsa.sigma.reclamos.application;

import com.ciemsa.sigma.reclamos.domain.CanalMensajeria;
import com.ciemsa.sigma.reclamos.domain.CanalNoDisponibleException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Manda la respuesta por el canal, fuera de toda transacción (#184). Si el canal no respondió o
 * falló de su lado (5xx), reintenta una vez; con un 4xx no, tampoco con 429, porque pide esperar.
 * Una falla no se propaga: lo que dijo la persona ya quedó guardado y con {@code /start} se repite
 * la pregunta.
 */
@Slf4j
@Component
class EnvioRespuestas {

  void enviar(
      CanalMensajeria canal, String idChat, Long idReclamo, RespuestaConversacion respuesta) {
    try {
      try {
        mandar(canal, idChat, respuesta);
      } catch (CanalNoDisponibleException ex) {
        if (!convieneReintentar(ex)) {
          throw ex;
        }
        mandar(canal, idChat, respuesta);
      }
    } catch (CanalNoDisponibleException ex) {
      log.warn("No se pudo enviar la respuesta del reclamo {}: {}", idReclamo, ex.getMessage());
    }
  }

  private static boolean convieneReintentar(CanalNoDisponibleException ex) {
    return ex.getStatus() == null || ex.getStatus() >= 500;
  }

  private static void mandar(
      CanalMensajeria canal, String idChat, RespuestaConversacion respuesta) {
    switch (respuesta.tipo()) {
      case TEXTO -> canal.enviarTexto(idChat, respuesta.texto());
      case OPCIONES -> canal.enviarOpciones(idChat, respuesta.texto(), respuesta.opciones());
      case PEDIDO_UBICACION -> canal.pedirUbicacion(idChat, respuesta.texto());
    }
  }
}
