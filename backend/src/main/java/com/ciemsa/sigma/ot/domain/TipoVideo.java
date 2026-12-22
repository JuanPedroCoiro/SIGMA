package com.ciemsa.sigma.ot.domain;

import com.ciemsa.sigma.shared.archivos.TipoImagen;
import java.util.Optional;

/**
 * Tipos de video aceptados (#119). Como las fotos ({@link TipoImagen}), se reconocen por los
 * primeros bytes del archivo, no por la extensión ni por el tipo que declara quien lo sube.
 */
public enum TipoVideo {
  MP4("video/mp4", "mp4"),
  MOV("video/quicktime", "mov"),
  WEBM("video/webm", "webm");

  private final String mime;
  private final String extension;

  TipoVideo(String mime, String extension) {
    this.mime = mime;
    this.extension = extension;
  }

  public String mime() {
    return mime;
  }

  public String extension() {
    return extension;
  }

  /**
   * MP4 y MOV empiezan con la caja «ftyp» (bytes 4 a 7, después de su tamaño); la marca que sigue
   * (bytes 8 a 11) distingue MOV («qt» y dos espacios) del resto, que es MP4.
   *
   * <p>WEBM (Matroska): 1A 45 DF A3.
   */
  public static Optional<TipoVideo> detectar(byte[] contenido) {
    if (empiezaCon(contenido, 4, 'f', 't', 'y', 'p') && contenido.length >= 12) {
      return Optional.of(empiezaCon(contenido, 8, 'q', 't', ' ', ' ') ? MOV : MP4);
    }
    if (empiezaCon(contenido, 0, 0x1A, 0x45, 0xDF, 0xA3)) {
      return Optional.of(WEBM);
    }
    return Optional.empty();
  }

  private static boolean empiezaCon(byte[] contenido, int desde, int... firma) {
    if (contenido.length < desde + firma.length) {
      return false;
    }
    for (int i = 0; i < firma.length; i++) {
      if ((contenido[desde + i] & 0xFF) != firma[i]) {
        return false;
      }
    }
    return true;
  }
}
