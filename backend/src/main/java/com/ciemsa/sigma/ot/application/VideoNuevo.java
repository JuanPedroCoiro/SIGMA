package com.ciemsa.sigma.ot.application;

import com.ciemsa.sigma.ot.domain.TipoVideo;
import com.ciemsa.sigma.ot.domain.VideoInvalidoException;

/**
 * Un video recién subido, todavía sin validar (#119). Sin MultipartFile: la capa web queda en api.
 * La duración (hasta 60 s) la controla el frontend: en el backend haría falta ffprobe.
 */
public record VideoNuevo(String nombreOriginal, byte[] contenido) {

  public static final long TAMANIO_MAXIMO = 50L * 1024 * 1024;

  /** MP4, MOV o WEBM de hasta 50 MB, reconocido por el contenido. Devuelve su tipo. */
  public TipoVideo validar() {
    String nombre = nombreOriginal == null ? "El video" : "«" + nombreOriginal + "»";
    if (contenido.length == 0) {
      throw new VideoInvalidoException(nombre + " está vacío.");
    }
    if (contenido.length > TAMANIO_MAXIMO) {
      throw new VideoInvalidoException(nombre + " supera los 50 MB.");
    }
    return TipoVideo.detectar(contenido)
        .orElseThrow(
            () -> new VideoInvalidoException(nombre + " no es un video MP4, MOV ni WEBM."));
  }
}
