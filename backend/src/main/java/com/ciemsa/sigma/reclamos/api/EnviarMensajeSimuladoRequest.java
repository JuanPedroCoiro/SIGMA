package com.ciemsa.sigma.reclamos.api;

import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje;
import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje.BotonElegido;
import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje.Texto;
import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje.Ubicacion;
import com.ciemsa.sigma.shared.domain.ReglaNegocioException;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/**
 * Un mensaje de la persona simulada: uno solo de texto, ubicación (latitud y longitud) o botón (el
 * valor de la opción elegida). La foto va por multipart.
 */
public record EnviarMensajeSimuladoRequest(
    @NotBlank @Size(max = 100) String idChat,
    @Size(max = 100) String idExterno,
    @Size(max = 4096) String texto,
    BigDecimal latitud,
    BigDecimal longitud,
    @Size(max = 64) String boton) {

  ContenidoMensaje contenido() {
    boolean hayTexto = texto != null;
    boolean hayUbicacion = latitud != null || longitud != null;
    boolean hayBoton = boton != null;
    int cuantos = (hayTexto ? 1 : 0) + (hayUbicacion ? 1 : 0) + (hayBoton ? 1 : 0);
    if (cuantos != 1) {
      throw new ReglaNegocioException("Mandá un solo contenido: texto, ubicación o botón.");
    }
    if (hayTexto) {
      return new Texto(texto);
    }
    if (hayUbicacion) {
      return new Ubicacion(latitud, longitud);
    }
    return new BotonElegido(boton, null);
  }
}
