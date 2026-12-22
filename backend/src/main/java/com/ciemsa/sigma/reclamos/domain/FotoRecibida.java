package com.ciemsa.sigma.reclamos.domain;

import com.ciemsa.sigma.reclamos.domain.FotoRechazadaException.Motivo;
import com.ciemsa.sigma.shared.archivos.TipoImagen;
import java.util.Objects;

/**
 * Una foto que mandó la persona, ya controlada. El tipo sale de los bytes ({@link
 * TipoImagen#detectar}), nunca de lo que declara el canal. La misma regla para todos los canales.
 */
public record FotoRecibida(TipoImagen tipo, byte[] contenido) {

  public FotoRecibida {
    Objects.requireNonNull(tipo);
    Objects.requireNonNull(contenido);
  }

  public static FotoRecibida de(byte[] contenido, long tamanioMaximo) {
    if (contenido.length > tamanioMaximo) {
      throw new FotoRechazadaException(Motivo.DEMASIADO_GRANDE);
    }
    return TipoImagen.detectar(contenido)
        .map(tipo -> new FotoRecibida(tipo, contenido))
        .orElseThrow(() -> new FotoRechazadaException(Motivo.NO_ES_IMAGEN));
  }

  /** Sin el contenido. */
  @Override
  public String toString() {
    return "FotoRecibida[tipo=%s, bytes=%d]".formatted(tipo, contenido.length);
  }
}
