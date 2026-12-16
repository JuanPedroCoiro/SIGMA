package com.ciemsa.sigma.ot.infrastructure;

import java.time.Instant;
import java.time.OffsetDateTime;

/** Conversión de columnas de las consultas nativas que no se mapean solas. */
final class ColumnasNativas {

  private ColumnasNativas() {}

  /** El driver devuelve TIMESTAMPTZ como Instant u OffsetDateTime según la versión de Hibernate. */
  static Instant instante(Object valor, String columna) {
    return switch (valor) {
      case null -> null;
      case Instant instante -> instante;
      case OffsetDateTime fecha -> fecha.toInstant();
      case java.sql.Timestamp marca -> marca.toInstant();
      default -> throw new IllegalStateException("Fecha inesperada en " + columna + ": " + valor);
    };
  }
}
