package com.ciemsa.sigma.ot.domain;

import com.ciemsa.sigma.shared.domain.ConflictoException;

/** El incidente ya tiene su video: admite uno solo (#119) (409). */
public class VideoYaCargadoException extends ConflictoException {

  public VideoYaCargadoException() {
    super("video-ya-cargado", "El incidente ya tiene un video. Admite uno solo.");
  }
}
