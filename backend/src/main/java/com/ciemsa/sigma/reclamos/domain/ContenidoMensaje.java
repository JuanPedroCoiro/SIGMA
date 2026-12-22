package com.ciemsa.sigma.reclamos.domain;

import com.ciemsa.sigma.shared.domain.ReglaNegocioException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/** Qué mandó la persona, sin nada propio del canal. */
public sealed interface ContenidoMensaje {

  record Texto(String texto) implements ContenidoMensaje {
    public Texto {
      texto = obligatorio(texto, "El texto");
    }
  }

  /** Una foto: {@code idArchivo} es la referencia del canal para descargarla. */
  record Foto(String idArchivo, String leyenda) implements ContenidoMensaje {
    public Foto {
      idArchivo = obligatorio(idArchivo, "La foto");
      leyenda = leyenda == null || leyenda.isBlank() ? null : leyenda.strip();
    }
  }

  /** Con seis decimales, como las coordenadas del reclamo. */
  record Ubicacion(BigDecimal latitud, BigDecimal longitud) implements ContenidoMensaje {
    private static final BigDecimal LATITUD_MAXIMA = BigDecimal.valueOf(90);
    private static final BigDecimal LONGITUD_MAXIMA = BigDecimal.valueOf(180);

    public Ubicacion {
      if (latitud == null || longitud == null) {
        throw new ReglaNegocioException("La ubicación necesita latitud y longitud.");
      }
      if (latitud.abs().compareTo(LATITUD_MAXIMA) > 0
          || longitud.abs().compareTo(LONGITUD_MAXIMA) > 0) {
        throw new ReglaNegocioException("La ubicación está fuera de rango.");
      }
      latitud = latitud.setScale(6, RoundingMode.HALF_UP);
      longitud = longitud.setScale(6, RoundingMode.HALF_UP);
    }
  }

  /**
   * La persona eligió un botón. {@code idConfirmacion} es un dato opaco del canal para confirmar la
   * elección (el id del callback en Telegram); puede ser null.
   */
  record BotonElegido(String valor, String idConfirmacion) implements ContenidoMensaje {
    public BotonElegido {
      valor = obligatorio(valor, "La opción elegida");
    }
  }

  /** Algo que el canal no admite (audio, sticker, documento): se le explica qué puede mandar. */
  record NoAdmitido() implements ContenidoMensaje {}

  private static String obligatorio(String valor, String que) {
    if (valor == null || valor.isBlank()) {
      throw new ReglaNegocioException(que + " no puede venir vacío.");
    }
    return Objects.requireNonNull(valor);
  }
}
