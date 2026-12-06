package com.ciemsa.sigma.ot.domain;

import com.ciemsa.sigma.shared.domain.ReglaNegocioException;

/** El video está vacío, supera los 50 MB o no es MP4, MOV ni WEBM (#119) (400). */
public class VideoInvalidoException extends ReglaNegocioException {

  public VideoInvalidoException(String mensaje) {
    super("video-invalido", mensaje);
  }
}
