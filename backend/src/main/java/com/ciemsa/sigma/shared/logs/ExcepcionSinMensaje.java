package com.ciemsa.sigma.shared.logs;

/**
 * Copia de una excepción para el log con las clases y la traza, sin los mensajes: los de la base,
 * de Hibernate o de un JSON pueden traer lo que escribió una persona (#184).
 */
public final class ExcepcionSinMensaje extends Exception {

  private static final int CAUSAS_MAXIMAS = 10;

  private ExcepcionSinMensaje(Throwable original, int restantes) {
    super(
        original.getClass().getName(),
        original.getCause() == null || restantes == 0
            ? null
            : new ExcepcionSinMensaje(original.getCause(), restantes - 1));
    setStackTrace(original.getStackTrace());
  }

  public static ExcepcionSinMensaje de(Throwable original) {
    return new ExcepcionSinMensaje(original, CAUSAS_MAXIMAS);
  }
}
