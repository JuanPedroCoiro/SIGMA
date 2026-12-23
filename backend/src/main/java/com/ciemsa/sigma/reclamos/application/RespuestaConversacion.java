package com.ciemsa.sigma.reclamos.application;

import com.ciemsa.sigma.reclamos.domain.Opcion;
import java.util.ArrayList;
import java.util.List;

/** Lo que se le contesta a la persona: una sola respuesta por mensaje, con los avisos adentro. */
record RespuestaConversacion(Tipo tipo, String texto, List<Opcion> opciones) {

  enum Tipo {
    TEXTO,
    OPCIONES,
    PEDIDO_UBICACION
  }

  static RespuestaConversacion texto(String texto) {
    return new RespuestaConversacion(Tipo.TEXTO, texto, List.of());
  }

  static RespuestaConversacion opciones(String texto, List<Opcion> opciones) {
    return new RespuestaConversacion(Tipo.OPCIONES, texto, List.copyOf(opciones));
  }

  static RespuestaConversacion pedidoUbicacion(String texto) {
    return new RespuestaConversacion(Tipo.PEDIDO_UBICACION, texto, List.of());
  }

  /** La misma pregunta con otras palabras, cuando lo que escribió la persona no alcanza. */
  RespuestaConversacion conTexto(String otro) {
    return new RespuestaConversacion(tipo, otro, opciones);
  }

  RespuestaConversacion conAvisos(List<String> avisos) {
    List<String> partes = new ArrayList<>(avisos);
    partes.add(texto);
    return conTexto(String.join("\n\n", partes));
  }
}
