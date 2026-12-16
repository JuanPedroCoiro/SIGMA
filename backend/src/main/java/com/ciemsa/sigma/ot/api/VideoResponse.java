package com.ciemsa.sigma.ot.api;

import com.ciemsa.sigma.ot.domain.VideoIncidente;
import java.time.Instant;

/** El video del incidente, sin el contenido: {@code url} lo devuelve, de a partes si se pide. */
public record VideoResponse(
    Long id, String nombreOriginal, String tipo, long tamanioBytes, Instant subidoEn, String url) {

  static VideoResponse de(VideoIncidente video) {
    return new VideoResponse(
        video.getId(),
        video.getNombreOriginal(),
        video.getTipo().mime(),
        video.getTamanioBytes(),
        video.getCreadoEn(),
        "/api/v1/incidentes/" + video.getIdIncidente() + "/video/contenido");
  }
}
