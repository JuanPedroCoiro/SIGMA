package com.ciemsa.sigma.reclamos.domain;

import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * El valor de un botón: {@code idReclamo:turno:ACCION}, y {@code :idInstalacion} si elige una. Solo
 * ids, porque Telegram acepta hasta 64 bytes. El turno vence los botones de preguntas anteriores,
 * aunque la conversación haya vuelto al mismo paso.
 */
public record EleccionBoton(Long idReclamo, int turno, AccionBoton accion, Long idInstalacion) {

  private static final Pattern FORMATO =
      Pattern.compile("(\\d{1,18}):(\\d{1,9}):([A-Z_]{1,20})(?::(\\d{1,18}))?");

  public EleccionBoton {
    Objects.requireNonNull(idReclamo);
    Objects.requireNonNull(accion);
    if ((accion == AccionBoton.INSTALACION) != (idInstalacion != null)) {
      throw new IllegalArgumentException("Solo el botón de una instalación lleva su id.");
    }
  }

  /** Un botón de la pregunta actual del reclamo. */
  public static EleccionBoton de(Reclamo reclamo, AccionBoton accion) {
    return new EleccionBoton(reclamo.getId(), reclamo.getTurno(), accion, null);
  }

  public static EleccionBoton deInstalacion(Reclamo reclamo, Long idInstalacion) {
    return new EleccionBoton(
        reclamo.getId(), reclamo.getTurno(), AccionBoton.INSTALACION, idInstalacion);
  }

  public String valor() {
    String base = idReclamo + ":" + turno + ":" + accion;
    return idInstalacion == null ? base : base + ":" + idInstalacion;
  }

  /** Vacío si el valor no lo armó SIGMA. */
  public static Optional<EleccionBoton> leer(String valor) {
    Matcher partes = FORMATO.matcher(valor);
    if (!partes.matches()) {
      return Optional.empty();
    }
    try {
      return Optional.of(
          new EleccionBoton(
              Long.valueOf(partes.group(1)),
              Integer.parseInt(partes.group(2)),
              AccionBoton.valueOf(partes.group(3)),
              partes.group(4) == null ? null : Long.valueOf(partes.group(4))));
    } catch (IllegalArgumentException ex) {
      return Optional.empty();
    }
  }

  /** Es de la última pregunta de esa conversación, y sigue abierta. */
  public boolean vigenteEn(Reclamo reclamo) {
    return reclamo.getEstado() == EstadoReclamo.EN_CONVERSACION
        && idReclamo.equals(reclamo.getId())
        && turno == reclamo.getTurno()
        && reclamo.getPaso().admite(accion);
  }
}
