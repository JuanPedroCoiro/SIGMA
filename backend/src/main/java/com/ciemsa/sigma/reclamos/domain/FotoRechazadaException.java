package com.ciemsa.sigma.reclamos.domain;

import com.ciemsa.sigma.shared.domain.ReglaNegocioException;
import java.util.Map;

/** La foto que mandó la persona no se acepta: pasa del tope o no es una imagen reconocida. */
public class FotoRechazadaException extends ReglaNegocioException {

  public enum Motivo {
    DEMASIADO_GRANDE,
    NO_ES_IMAGEN
  }

  private final Motivo motivo;

  public FotoRechazadaException(Motivo motivo) {
    super(
        "foto-rechazada",
        motivo == Motivo.DEMASIADO_GRANDE
            ? "La foto no puede pasar de 10 MB."
            : "El archivo no es una foto JPEG, PNG ni WEBP.");
    this.motivo = motivo;
  }

  public Motivo getMotivo() {
    return motivo;
  }

  @Override
  public Map<String, Object> getPropiedades() {
    return Map.of("motivo", motivo);
  }
}
